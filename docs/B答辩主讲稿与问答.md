# B 答辩主讲稿、代码说明与常见问答

适用成员：B 彭乔茜。按 2026-12-18 当前代码核对位置。

本材料用于答辩前理解和排练；现场按老师要求关闭 AI 工具。是否允许查看笔记，以老师规定为准。

## 一、先掌握的四句话

1. **代理**：让一个对象代替原对象接收调用，再把真正工作交给原对象。
2. **代理增强**：借助代理，在业务执行前后增加日志、计时等功能。
3. **责任链**：把日志、计时分别做成处理环节，用 proceed 依次推进。
4. **装饰器**：保留原来的接口，在原对象外包一层，增加功能。本项目增加 Bean 获取统计。

你的工作有两条路径，不要混在一起：

```text
获取对象：Context.getBean → 统计装饰器 → 原始工厂 → 容器查找和创建

使用对象：业务接口调用 → JDK代理 → 日志 → 计时 → 业务方法
```

获取成功不代表业务必然成功；业务方法调用次数不等于 Bean 获取次数。

## 二、现场主讲稿（约 1分半至2分钟）

以下“讲稿”可以直接练习；“代码含义”用于理解和追问，不需要全部念出。

### 第1段：承接 A，介绍代理增强

**屏幕操作：打开 [ProxyFactory.java](../minispring-core/src/main/java/edu/course/minispring/aop/ProxyFactory.java)，定位 `createProxy`，当前第68行。**

**讲稿：**

> 接着 A 的容器部分，我负责业务调用的日志和计时，以及 Bean 获取统计。
>
> 为了避免每个业务方法都重复写日志，我们使用 JDK 接口代理。调用者先调用代理，代理安排日志和计时，再执行原始业务对象的方法。
>
> 这里的 newProxyInstance 根据业务接口创建代理对象。接口调用进入处理器后，找到对应实现方法，检查它有没有 Monitored 标记。有标记就经过日志和计时两个拦截器，没有标记则直接执行目标。

**指给老师看的关键代码：**

```java
List<MethodInterceptor> chain = List.of(
        new LoggingInterceptor(output), new TimingInterceptor(output));

return Proxy.newProxyInstance(target.getClass().getClassLoader(),
        interfaces, (instance, method, args) -> {
            // Object 方法处理略
            Method implementation = target.getClass()
                    .getMethod(method.getName(), method.getParameterTypes());
            List<MethodInterceptor> selected =
                    implementation.isAnnotationPresent(Monitored.class)
                            ? chain : List.of();
            return new MethodInvocation(
                    target, implementation, args, selected).proceed();
        });
```

上面摘录省略了 Object 方法分支，其余含义如下：

| 代码 | 通俗含义 |
|---|---|
| `target` | 真正负责业务的原始对象，例如 VenueService |
| `chain` | 有顺序的处理列表：先日志，再计时 |
| `interfaces` | 代理需要实现的接口，例如 VenueOperations |
| `newProxyInstance` | Java 在运行时生成代理类并创建代理对象 |
| `(instance, method, args) -> ...` | 调用处理器；每次接口调用进入这段代码 |
| `instance` | 当前代理对象 |
| `method` | 这次调用的接口方法 |
| `args` | 这次传入的参数 |
| `getMethod(名字, 参数类型)` | 去原对象上找真正执行的方法；参数类型用于区分重载 |
| `? chain : List.of()` | 有注解选增强链，否则选空链 |
| `new MethodInvocation(...)` | 为本次调用保存信息和独立执行进度 |

**你必须理解：**代理实现业务接口，没有继承业务实现类。因此用 `VenueOperations` 获取和注入增强对象；代理不能被当作 `VenueService`。

### 第2段：解释责任链和异常

**屏幕操作：打开 [MethodInvocation.java](../minispring-core/src/main/java/edu/course/minispring/aop/MethodInvocation.java)，定位 `proceed`，第28行。**

**讲稿：**

> MethodInvocation 保存这次调用的目标、方法、参数和执行进度。proceed 根据 index 先进入日志，再进入计时，链结束后反射调用真正的业务方法。返回时按相反顺序退出。
>
> 每次调用都创建新的 MethodInvocation，避免上次的进度影响下次调用。目标调用产生的反射包装异常，会在这里解包，让真实业务异常继续向上传播。

**关键代码：**

```java
public Object proceed() throws Throwable {
    if (index < interceptors.size()) {
        return interceptors.get(index++).invoke(this);
    }
    if (invoked) {
        throw new IllegalStateException("Target method already invoked");
    }
    invoked = true;
    try {
        return method.invoke(target, arguments);
    } catch (InvocationTargetException exception) {
        throw exception.getCause();
    }
}
```

**逐句解释：**

- `index`：下一个要进入的拦截器位置，初始为0。
- `index < interceptors.size()`：还有没有拦截器没进入。
- `get(index++)`：取当前环节，同时把位置移向下一个。
- `invoke(this)`：把同一次调用的信息交给该环节。`this` 是当前 MethodInvocation。
- `invoked`：防止同一次调用重复执行目标，当前拦截器各推进一次，目标执行一次。
- `method.invoke(target, arguments)`：通过反射调用。运行时按方法信息，在目标对象上执行，传入本次参数。
- `getCause()`：取出反射包装里面的原始异常。
- `return`：逐层把业务结果传回调用者，不能丢掉业务返回值。

**可以在纸上画这条执行过程：**

```text
第一次 proceed：index=0 → 日志，index变1
  日志调用 proceed：index=1 → 计时，index变2
    计时调用 proceed：链已走完 → 目标方法
    目标返回 → 退出计时
  退出日志
结果回到调用者
```

### 第3段：解释失败也有计时

**屏幕操作：打开 [TimingInterceptor.java](../minispring-core/src/main/java/edu/course/minispring/aop/TimingInterceptor.java)，定位 `invoke`，第14行。**

**讲稿：**

> 计时在执行前记录起点，把耗时输出放在 finally 中，因此业务失败时也会记录耗时。日志拦截器同样会输出结束信息，并在记录失败后继续抛出异常。

**关键代码：**

```java
long start = System.nanoTime();
try {
    return invocation.proceed();
} finally {
    output.accept("[TIME] " + invocation.method().getName()
            + " elapsedNs=" + (System.nanoTime() - start));
}
```

含义：记录起点 → 执行后续环节 → 无论返回或抛异常都计算时间差。`nanoTime` 用于测量时间间隔，不是年月日时间。

**日志代码备用位置：**[LoggingInterceptor.java](../minispring-core/src/main/java/edu/course/minispring/aop/LoggingInterceptor.java)，第14行 `invoke`。

```java
output.accept("[LOG] start " + name);
try {
    Object result = invocation.proceed();
    output.accept("[LOG] success " + name);
    return result;
} catch (Throwable failure) {
    output.accept("[LOG] failed " + name + ": "
            + failure.getClass().getSimpleName());
    throw failure;
} finally {
    output.accept("[LOG] end " + name);
}
```

- `output.accept`：输出文字；演示输出到控制台，测试可存进列表。
- `proceed`：执行后面的环节，这里先进入计时。
- `result`：保存业务结果，例如场地回执，最终原样返回。
- `catch`：记录后续执行的异常；`throw failure` 继续向上抛，不能假装成功。
- `finally`：正常或异常都尝试输出结束。

正常顺序：`LOG start → TIME start → 目标 → TIME elapsedNs → LOG success → LOG end`。

失败顺序：`LOG start → TIME start → 目标抛异常 → TIME elapsedNs → LOG failed → LOG end`。

框架输出五条；测试额外记录目标，完整轨迹六项。以上行为以输出器正常工作为前提，当前没有输出器故障隔离。

### 第4段：解释统计并交给 C

**屏幕操作：打开 [MetricsBeanFactory.java](../minispring-core/src/main/java/edu/course/minispring/metrics/MetricsBeanFactory.java)，先指第9行的接口和 delegate，再指第28行 `measure`。**

**讲稿：**

> Bean 获取统计使用装饰器。这个类与原始工厂实现同一个 BeanFactory 接口，内部保存原工厂。真正的获取交给原工厂，自己只增加成功、失败计数。
>
> 这里只统计外部 getBean 请求。内部解析依赖直接走 getOrCreate，不再经过统计入口，所以一次获取即使创建多个依赖，也只计一次。业务方法调用不会增加获取次数。
>
> 和容器接入时，单例缓存最终代理，销毁保留的原对象，构造器依赖也注入最终对象。相关测试验证了调用顺序、异常和统计边界。下面由 C 介绍真正执行的图书业务规则。

**关键代码：**

```java
public final class MetricsBeanFactory implements BeanFactory {
    private final BeanFactory delegate;
    private long successful;
    private long failed;
    // 其余成员略
}
```

上面是类结构摘录；实际方法如下：

```java
public Object getBean(String name) {
    return measure(() -> delegate.getBean(name));
}

private synchronized <T> T measure(Supplier<T> request) {
    try {
        T result = request.get();
        successful++;
        return result;
    } catch (RuntimeException | Error failure) {
        failed++;
        throw failure;
    }
}
```

| 语句 | 含义 |
|---|---|
| `implements BeanFactory` | 仍然提供原来的获取接口 |
| `delegate` | 被包装的原始工厂 |
| `() -> delegate.getBean(name)` | 把获取操作交给 measure 安排执行 |
| `Supplier<T>` | 一项能返回结果的工作 |
| `request.get()` | 真正执行获取 |
| `<T> T` | 可以返回不同类型的对象 |
| `successful++` | 获取正常返回，成功加一 |
| `failed++; throw failure;` | 失败加一，并继续抛出原异常 |
| `synchronized` | 同一统计对象的更新互斥执行，不代表整个业务线程安全 |

第39行返回 `new BeanAccessStats(successful + failed, successful, failed)`；每次返回新的只读快照，旧快照不会随计数变化。

## 三、被追问时的代码定位表

行号可能随注释增减变化，优先按类名和方法名搜索。以下路径相对项目根目录。

| 问题 | 文件和当前位置 | 重点 |
|---|---|---|
| 注解定义 | `minispring-core/src/main/java/edu/course/minispring/annotation/Monitored.java` 第8行 | RUNTIME 运行时可读，METHOD 用于方法 |
| 业务在哪里标记 | `demo-venue/src/main/java/edu/course/venue/service/VenueService.java` 第34行 | reserve 上的 Monitored |
| 业务调用入口 | `demo-venue/src/main/java/edu/course/venue/app/VenueApplication.java` 第35行 | 按接口 getBean，然后 reserve |
| 无注解是否代理 | `minispring-core/src/main/java/edu/course/minispring/aop/ProxyFactory.java` 第27行 `wrapIfNeeded` | 第33行筛方法，没有则返回原对象；随后检查接口可调用性 |
| 代理如何创建 | 同文件第68行 `createProxy` | 第71行 newProxyInstance，第82行查实现方法 |
| 链如何执行 | `minispring-core/src/main/java/edu/course/minispring/aop/MethodInvocation.java` 第28行 | index、invoked、反射、解包 |
| 创建顺序 | `minispring-core/src/main/java/edu/course/minispring/context/MiniApplicationContext.java` 第194行 `createBean` | 第209行创建，第210行Init，第215行代理 |
| 原对象保存 | 同文件第231行 | singletonTargets保存target，返回exposed给作用域缓存 |
| 注入为什么也是代理 | 同文件第268行 `resolveArguments` | 第286行获取最终对象并检查参数类型 |
| 销毁 | 同文件第149行 `close` | 成功创建的单例逆序销毁原对象 |
| 统计接入 | 同文件第63行构造器 | 第66行包装原始工厂 |
| 外部统计入口 | 同文件第96、120行 `getBean` | 委托metrics |
| 原始工厂 | `minispring-core/src/main/java/edu/course/minispring/context/DefaultBeanFactory.java` 第22行 | 委托Context.lookup，不负责计数 |

## 四、三个模式为什么用、怎样工作

### 1. 代理模式

**含义：**用另一个对象代替原对象接收调用，控制访问过程。

**本项目：**JDK生成实现业务接口的代理，调用先进入处理器，再到原对象。

**为什么用：**多个业务都需要日志、计时，不想在每个业务方法里重复编写。

**代价：**当前方案要求接口；通过原对象内部 `this` 发起的自调用不经过代理，不能再次触发增强。

### 2. 责任链

**含义：**把多个处理环节串起来，各环节负责自己的工作，推进后续处理。

**本项目：**日志先进入，计时后进入，最后到目标，退出顺序相反。

**为什么用：**日志和计时各自维护，避免全部堆在一个调用处理器中；链顺序明确，便于组合扩展。

**代价：**需要维护每次调用的进度，必须理解嵌套返回和异常传播。

### 3. 装饰器模式

**含义：**保持原接口，在外面包一层，给原有功能增加能力。

**本项目：**MetricsBeanFactory和原始工厂都实现BeanFactory，前者包装后者，增加计数。

**为什么用：**统计不用混入查找、创建算法，且可以明确控制统计边界。

**代价：**增加一层委托，若包装重复可能重复计数。

**区别记法：**代理负责接住业务调用；责任链组织接住后的多个处理；统计装饰器给原工厂增加计数。代理和装饰器结构可能相似，结合目的和具体代码解释。

## 五、可能提的问题与参考回答

### 1. 什么是JDK接口代理？

Java根据指定接口，在运行时生成实现这些接口的代理对象。接口方法调用统一进入调用处理器，由处理器安排增强并调用原对象。无需手写每个代理方法。

### 2. 为什么必须按接口获取？final类还能代理吗？

代理实现接口，没有继承目标实现类，因此不能当作实现类使用；目标类是final也不妨碍当前接口代理。增强对象按实现类获取或注入会明确报错。

### 3. Monitored自己会打印日志吗？只标接口可以吗？

不会。它是运行时方法标记，代理读到后才安排处理。当前检查实现方法，只有接口标记不会作为增强依据。

### 4. 没标注的方法怎么办？无接口的方法怎么办？

无注解方法使用空链，仍执行目标。自动包装时，带注解的公开方法必须能通过接口调用，否则明确报错。没有任何监控方法的对象直接返回原对象。

### 5. 为什么每次都new MethodInvocation？

它保存index和invoked等本次调用进度；如果共享，上次结束的位置会影响下次。当前拦截器不保存调用游标。

### 6. 为什么日志在外层，计时在内层？

链按日志、计时排列。日志覆盖整次增强调用，计时围绕后续链和目标；因此计时先退出，日志后退出。外层开始、成功、结束日志不在计时区间内。

### 7. 计时包含通知吗？能证明性能好吗？

同步监听器在业务方法内部执行，因此包含它们的时间。单次nanoTime差值只说明这次调用耗时，不能当作性能基准结论。

### 8. 异常为什么要getCause？assertSame证明什么？

反射给业务异常套了InvocationTargetException，getCause取出真实异常。assertSame验证同一异常实例，比只检查异常类型更直接。接口未声明的受检异常还可能被JDK代理包装，不能承诺所有异常都绝不包装。

### 9. 为什么要throw failure？

只打印会让上层误以为正常结束。继续抛出才能保留失败语义；增强不应吞掉正常应传出的业务异常。

### 10. 目标为什么只执行一次？

当前日志、计时都只调用一次proceed；链结束后反射调用目标，并用invoked防止同一次调用重复执行。当前链不是任意重试型链。

### 11. 如何处理equals、hashCode、toString？

ProxyFactory里单独处理Object方法：equals按代理身份比较，hashCode用代理身份值，toString返回代理说明，不进入业务日志链。

### 12. 为什么先初始化再代理？为什么保存两个对象？

先让真实业务对象初始化完成。对外缓存代理，保证调用被增强；单独保存target，关闭时执行它的Destroy，因为生命周期方法不一定在业务接口中。

### 13. 代理创建失败怎么办？原型怎么办？

初始化后包装失败，会尝试Destroy清理目标，再抛创建异常，失败创建不缓存。原型正常获取时每次创建、初始化和包装，容器正常close不自动销毁原型。

### 14. 获取一个服务，内部创建三个依赖，统计几次？

一次外部请求只计一次。内部resolveArguments直接调用getOrCreate，不重新经过公共getBean和统计装饰器。

### 15. 单例缓存命中也算吗？业务失败算吗？

缓存命中仍是一次外部获取，算成功；业务失败不增加获取失败数，因为已经不在getBean中，而是在调用业务对象。

### 16. 未启动、已关闭或缺失Bean时算失败吗？

这些错误发生在外部获取统计边界之内，因此计一次失败。注册、启动、关闭和读取快照本身不计获取次数。

### 17. 快照为什么不会变化？计数线程安全吗？

每次返回新的BeanAccessStats record，保存当时数值，之后计数变化不修改旧对象。measure和读取快照同步，保护计数一致性；这不代表业务对象都线程安全。

### 18. 统计题：两次成功获取、一次失败、十次业务调用，结果？

总数3、成功2、失败1。十次业务调用不增加Bean获取计数。恒等式为总数=成功+失败。

### 19. 构造器注入后还会增强吗？

会。内部getOrCreate返回最终暴露对象，可能就是代理，再检查是否适配构造器参数类型。所以使用接口注入，后续调用仍经过代理。

### 20. 通知失败为什么AOP可能仍输出success？

图书业务先改状态、保存记录，再同步发布事件。短信适配器抛出的运行时异常被事件总线隔离，业务方法正常返回，AOP就记success。当前没有因此回滚业务，也没有通知重试。

### 21. 是不是所有失败都不会改数据？

不是。已验证的是规则校验等具体失败路径发生在变更之前，不是通用事务回滚。通知发生在修改之后；不能把“校验失败不修改”说成“任意异常都回滚”。

### 22. 为什么不用直接在业务里写日志、直接在Context里计数？

都能实现，但容易重复或把职责混在一起。代理和链集中管理调用增强，装饰器隔离统计；代价是多一些类和间接调用，需要维护清楚边界。

## 六、对应测试：说出结论后指证据

测试目录：`minispring-tests/src/test/java/edu/course/tests/framework/`。

| 结论 | 测试与当前位置 | 看什么断言 |
|---|---|---|
| 顺序完整、目标一次 | `AopProxyTest.java` 第123行 `t09_recordsCompleteChainWithTargetExecutingOnce` | 完整轨迹及目标计数 |
| 原异常、退出顺序 | 同文件第136行 `t10_runtimeFailureKeepsIdentityAndBothExitStepsInOrder` | assertSame，计时退出早于日志 |
| 实现类获取/注入失败 | `ContextAopMetricsTest.java` 第175行 `t11_concreteLookupAndInjectionReportInterfaceRequirement` | 明确异常与接口要求 |
| 两成功一失败 | 同文件第120行 `t12_defaultFactoryIntegrationCountsTwoSuccessesAndOneFailureOnly` | (3,2,1)，业务调用不增加统计 |
| 注入代理、不重复计数 | 同文件第92行 `t13_constructorInjectionUsesProxyAndDoesNotIncreaseExternalCount` | 注入对象有增强，内部依赖不计数 |
| 原型独立 | 同文件第108行 `prototypesHaveSeparateProxiesAndAreNotAutomaticallyDestroyed` | 两次对象不同，正常close不销毁原型 |
| 快照和原异常 | `MetricsBeanFactoryTest.java` | 名称/类型获取、失败原异常、旧快照不变 |

测试口径：B专项19条=7+11+1。2026-12-17实际运行JDK21离线 `mvn verify`，全量95条、0失败、0错误、0跳过，BUILD SUCCESS；该次没有执行clean。两个业务入口也运行成功。本文件生成时只核对代码位置，没有重新运行测试，不将昨天结果说成今天重新实测。

## 七、排练时的操作顺序

提前打开标签：

1. ProxyFactory：第68行，说明代理入口和选链。
2. MethodInvocation：第28行，说明推进和反射异常。
3. TimingInterceptor：第14行，说明finally。
4. MetricsBeanFactory：第9、28行，说明包装和计数。
5. MiniApplicationContext：createBean和resolveArguments，留作追问。
6. AopProxyTest、ContextAopMetricsTest，留作证据。

时间紧时按“代理 → proceed → 统计”三个页面讲，计时finally口头补充；老师追问再打开对应文件。不要为了念完全部材料占满全组时间。

卡住时用这四句重新组织：

> 我们要解决什么问题？这段代码负责哪一步？正常和异常分别怎么走？哪个测试证明？

不必逐字背诵术语；先能用一次reserve调用把代理、两个拦截器和目标的进入退出过程讲清楚。
