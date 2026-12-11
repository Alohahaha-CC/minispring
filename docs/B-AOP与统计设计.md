# B：AOP 与 Bean 获取统计设计

## 实现范围

2026-12-11 完成 JDK 动态代理、实现方法上的 `@Monitored` 识别、日志/计时责任链、原异常传播、BeanFactory 统计装饰器，以及与 A 的容器、两个业务的集成。

| 文件 | 责任 |
|---|---|
| `aop/ProxyFactory` | 显式创建代理或自动包装监控对象，收集实现及继承的接口 |
| `aop/MethodInterceptor` | 统一拦截器接口 |
| `aop/MethodInvocation` | 每次调用独立维护责任链位置，反射调用目标，解包原异常 |
| `aop/LoggingInterceptor` | 开始、成功/失败及 finally 结束日志 |
| `aop/TimingInterceptor` | 使用 nanoTime 测量目标调用间隔，在 finally 输出耗时 |
| `metrics/MetricsBeanFactory` | 装饰 BeanFactory，统计成功/失败并提供不可变快照 |
| `context/MiniApplicationContext` | 初始化、包装、缓存、接口注入、原对象销毁与外部统计边界 |

## 调用时序

```mermaid
sequenceDiagram
    participant User as 调用者
    participant Proxy as JDK代理
    participant Log as 日志拦截器
    participant Timer as 计时拦截器
    participant Target as 原始业务对象
    User->>Proxy: 调用接口方法
    Proxy->>Proxy: 查找实现方法上的 Monitored
    Proxy->>Log: 新建 MethodInvocation 后 proceed
    Log->>Log: 输出 start
    Log->>Timer: proceed
    Timer->>Timer: 记录起始 nanoTime
    Timer->>Target: 反射调用业务方法一次
    Target-->>Timer: 返回结果或抛出异常
    Timer->>Timer: finally 输出 elapsedNs
    Timer-->>Log: 结果或原异常
    Log->>Log: 输出 success 或 failed，finally 输出 end
    Log-->>User: 返回结果或原异常
```

无注解的方法使用空拦截器链，仍调用同一个目标对象。`InvocationTargetException` 被解包为原始业务异常。`equals`、`hashCode` 使用代理身份，`toString` 返回代理说明，不触发业务日志。

## 创建、缓存与销毁

创建顺序为：解析构造器依赖 → 创建原始对象 → 执行 Init → 自动代理 → 记录原对象 → 将最终对外对象交给 Scope 缓存。

- 单例按名称缓存最终对象，名称获取与多个接口获取返回同一个代理。
- 原始目标单独保存在 `singletonTargets`，容器关闭时按成功创建逆序调用目标的 Destroy。即使一个目标销毁失败，也继续清理其他目标。
- prototype 每次创建、初始化和包装，不自动销毁。
- 创建失败不进入作用域缓存；初始化成功但代理包装失败时，尝试清理原对象，再抛出明确的创建异常。
- 构造器依赖注入使用最终对外对象，确保注入接口的调用也经过代理。
- 增强对象必须通过接口获取/注入。按实现类获取/注入时报 BeanCreationException，不暴露原对象绕过增强。
- 带监控注解的 public 方法若无法通过接口调用，会在自动包装时明确报错。

图书业务新增 `LibraryOperations` 接口，`LibraryService` 实现该接口，并为借阅、归还、挂失方法加监控注解。容器业务入口和集成测试改为按接口获取；既有借期、状态、事件及通知规则保持原实现。场地业务沿用 `VenueOperations`。

## 统计装饰器

```mermaid
flowchart LR
    Caller[外部 getBean] --> Context[MiniApplicationContext]
    Context --> Metrics[MetricsBeanFactory 装饰器]
    Metrics --> Factory[内部 BeanFactory]
    Factory --> Resolve[查找及创建对象]
    Resolve --> Dependencies[递归解析依赖]
    Dependencies --> Resolve
    Metrics --> Snapshot[成功数 失败数 总数快照]
```

统计只包住外部 `getBean(String)` 和 `getBean(Class)`，内部 `getOrCreate` 不经过装饰器。每次请求成功或失败各计一次，包含未启动、已关闭、找不到对象、类型不符、创建失败。读取快照、注册、启动、关闭及业务方法调用不计入请求。

恒等式：`totalRequests = successfulRequests + failedRequests`。快照使用已有 `BeanAccessStats` record，后续统计变化不影响旧快照。计数更新及读取同步，容器外部获取也保持原有同步边界。

## 模式与设计决策

- **代理**：通过接口访问原对象，在业务执行前后增加统一行为。优点是不用在每个业务方法里重复日志和计时；代价是 JDK 代理要求接口。替代方案是类代理，但需要额外字节码支持，本项目不采用。
- **责任链**：每个拦截器通过 proceed 传给下一环。日志在外层、计时在内层，便于分别维护和扩展。每次调用新建链状态，不能把游标放进共享拦截器。简单替代方案是在一个 InvocationHandler 中写完全部逻辑，但扩展时容易混杂。
- **装饰器**：MetricsBeanFactory 实现与被包装对象相同的 BeanFactory 接口，仅增加统计。保持容器内部依赖解析不计数，避免一次外部获取因依赖数量而得到不同请求数。替代方案是在公共方法直接累加，但会将统计实现耦合到容器中。

## 测试与实际结果

本次：Windows、JDK 25、Maven 3.9.10、编译目标 release 21。使用工作区临时依赖缓存执行：

```powershell
mvn -o "-Dmaven.repo.local=target/maven-repository" verify
```

结果：**79 项，0 失败、0 错误、0 跳过，BUILD SUCCESS**。本次未执行 clean，未在 JDK 21 运行时下复核；正式 JDK 21 clean verify 仍需执行。临时仓库位于 target，不提交，clean 会清除它。

| 测试类 | 条数 | 覆盖 |
|---|---|---|
| AopProxyTest | 5 | 结果和链顺序、无注解跳过、原异常及 finally、连续调用、代理身份 |
| ContextAopMetricsTest | 10 | T09—T13：自动代理及多接口单例、接口注入和统计边界、prototype、成功/失败计数、失败重试、具体类访问报错、无接口报错、继承接口、逆序清理及异常继续、并发获取计数 |
| MetricsBeanFactoryTest | 1 | 名称/类型两种获取、原异常、成功/失败计数、快照不可变 |
| VenueContainerWiringTest | 4（既有测试增强） | T14/V02：业务结果、Qualifier、单例、注入，增加代理身份和四条日志顺序断言 |
| LibrarySmsContainerWiringTest | 3（既有测试增强） | T18：短信渠道仍保留代理增强，借阅失败不发通知但仍记录耗时及失败 |

另外，场地与图书两个业务 main 入口实际运行成功，成功和失败路径均输出监控日志；其余既有测试保持通过。

## 当前限制

JDK 代理仅增强通过代理接口发起的调用。原对象内部的自调用不经过代理，不会额外触发监控。日志目前使用 Consumer 输出；正式业务默认输出到控制台，测试输出到列表。耗时单位为纳秒，属于一次实际运行的测量值，不用于性能基准结论。Bean 获取次数与业务方法调用次数是两种含义，当前只实现任务约定的前者。
