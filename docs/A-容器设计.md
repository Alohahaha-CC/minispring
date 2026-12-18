# A-容器设计

## 1. 负责范围

本人负责 MiniSpring 容器基础实现，包括 Bean 注册与查找、构造器依赖注入、`@Qualifier`、singleton/prototype 作用域、循环依赖检测、生命周期管理、`MiniApplicationContext` 以及后续 `DefaultBeanFactory` 职责拆分。

相关核心代码位于：

```text
minispring-core/src/main/java/edu/course/minispring/
├─ beans/
│  ├─ BeanDefinition.java
│  └─ BeanCreationException.java
├─ context/
│  ├─ MiniApplicationContext.java
│  └─ DefaultBeanFactory.java
└─ scope/
   ├─ Scope.java
   ├─ SingletonScope.java
   └─ PrototypeScope.java
```

## 2. 容器总体设计

容器对外实现 `ApplicationContext` 接口，提供：

- `register` → 注册 Bean 定义
- `start` → 切换到运行状态
- `getBean` → 获取 Bean
- `close` → 销毁容器管理的单例 Bean

Bean 的使用流程如下：

```text
注册 BeanDefinition
→ start 启动容器
→ getBean 按名称或类型获取
→ 按作用域复用或创建对象
→ 解析构造器依赖
→ 执行 @Init
→ 按需生成代理
→ 返回最终对外对象
→ close 时逆序执行 @Destroy
```

容器采用**惰性创建**。`register` 阶段仅保存 `BeanDefinition`，不会立即创建对象；只有首次调用 `getBean` 时，才通过反射创建实际 Bean。

## 3. BeanDefinition 与注册

`BeanDefinition` 使用 `record` 保存 Bean 的元数据：

```java
public record BeanDefinition(
        String name,
        Class<?> beanClass,
        ScopeType scope
){}
```

其中：

| 字段 | 作用 |
| --- | --- |
| `name` | Bean 的唯一名称 |
| `beanClass` | 用于反射创建对象的类型 |
| `scope` | Bean 的作用域 |

注册时会校验 Bean 名、类型和作用域不能为空，并拒绝重复注册。这样可以防止非法定义或名称覆盖进入容器。

## 4. 构造器依赖注入与 Qualifier

容器要求 Bean 具有唯一 `public` 构造器。创建 Bean 时，`MiniApplicationContext.resolveArguments` 会遍历构造器参数：

1. 无 `@Qualifier` 时，按参数类型查找唯一 Bean；
2. 有 `@Qualifier` 时，按名称和类型同时查找；
3. 对每个依赖调用 `getOrCreate`，递归创建或取得依赖；
4. 将依赖放入 `arguments` 数组；
5. 使用 `constructor.newInstance(arguments)` 创建目标对象。

例如场地服务依赖仓储和通知接口。容器会递归创建仓储；若通知接口存在多个实现，则通过 `@Qualifier("emailNoticeChannel")` 精确注入邮件通知实现。

若依赖不存在、存在多个候选实现，或指定名称对应的类型不匹配，容器都会抛出明确的 `BeanCreationException`。

## 5. Scope 策略设计

作用域部分采用**策略模式**。

```text
Scope
├─ SingletonScope
└─ PrototypeScope
```

`Scope` 接口统一定义：

```java
Object get(String beanName, Supplier<Object> creator);
```

| 作用域 | 行为 |
| --- | --- |
| `singleton` | 首次成功创建后缓存，后续按名称返回同一对象 |
| `prototype` | 不缓存，每次获取都重新创建对象 |

`SingletonScope` 在 `creator.get()` 成功后才写入缓存，因此依赖注入、初始化或代理创建失败时，不会缓存半初始化对象。

`PrototypeScope` 不保存对象引用。由于容器无法判断调用方何时不再使用 prototype 对象，因此容器不会在关闭时自动销毁 prototype Bean。

## 6. 循环依赖与异常处理

容器使用 `creationPath` 记录当前 Bean 创建路径。

例如：

```text
A → B → C → A
```

当容器再次发现 `A` 已处于创建路径中时，会抛出异常：

```text
Circular dependency: A -> B -> C -> A
```

本项目采用构造器注入，不提前暴露半初始化对象，因此对构造器循环依赖采用**快速失败**策略，避免无限递归或不完整对象泄漏。

## 7. 生命周期与代理协作

Bean 创建的核心顺序为：

```text
解析构造器参数
→ 反射创建原始 target
→ 执行 @Init
→ 按需调用 ProxyFactory 包装
→ 返回最终 exposed 对象
```

对于 singleton Bean：

- `SingletonScope` 缓存最终对外对象 `exposed`，它可能是 JDK 代理；
- `singletonTargets` 保存原始目标对象 `target`；
- 容器关闭时，按照初始化成功顺序的逆序，对原始 `target` 执行 `@Destroy`。

这样既能保证调用方获得带 AOP 增强的代理对象，也能保证真正定义生命周期方法的目标对象被正确销毁。

销毁过程中，某一个 Bean 的 `@Destroy` 失败不会阻止其他 Bean 清理；容器会继续销毁其他对象，最后再反馈最先发生的异常。重复调用 `close` 则直接返回。

## 8. DefaultBeanFactory 拆分

后续将基础 Bean 查找职责从 `MiniApplicationContext` 中拆出为 `DefaultBeanFactory`。

```text
MiniApplicationContext
→ MetricsBeanFactory
→ DefaultBeanFactory
→ lookup
```

职责划分如下：

| 组件 | 职责 |
| --- | --- |
| `MiniApplicationContext` | 对外 API、状态管理、依赖注入、生命周期协调 |
| `DefaultBeanFactory` | 原始 Bean 查找入口 |
| `MetricsBeanFactory` | 统计 Context 外部 Bean 获取请求 |

该拆分使统计装饰器可以包装默认工厂，而无需将统计逻辑写入 Context 的创建主流程，符合单一职责原则和开闭原则。

## 9. 模式应用

| 模式/思想 | 实现位置 | 作用 |
| --- | --- | --- |
| 工厂思想 | `DefaultBeanFactory`、反射创建逻辑 | 调用方无需关心对象如何创建 |
| 策略模式 | `Scope`、`SingletonScope`、`PrototypeScope` | 将不同作用域规则独立封装 |
| 外观模式 | `MiniApplicationContext` | 对外隐藏注册、查找、创建、缓存和销毁细节 |
| 装饰器协作 | `MetricsBeanFactory` 包装 `DefaultBeanFactory` | 在不修改工厂核心逻辑的前提下增加统计 |

## 10. 测试结果

本人负责的容器相关测试共 10 条，均通过：

| 测试类 | 测试数量 | 验证内容 |
| --- | --- | --- |
| `MiniApplicationContextTest` | 9 | 注册、查找、依赖注入、`@Qualifier`、Scope、循环依赖、生命周期等容器规则 |
| `DefaultBeanFactoryTest` | 1 | `DefaultBeanFactory` 拆分后的基础查找行为 |

最终执行：

```bash
mvn clean verify
```

全项目共执行 95 个测试，结果为：

```text
Failures: 0
Errors: 0
Skipped: 0
```

## 11. 个人总结

本次实现让我理解了 IoC 容器的核心不只是反射创建对象，而是统一管理对象定义、依赖关系、作用域和生命周期。通过将 `DefaultBeanFactory` 从 Context 中拆出，也进一步认识到职责分离的重要性：容器负责协调创建过程，工厂负责基础查找，统计功能通过装饰器扩展，从而降低后续维护和扩展的复杂度。