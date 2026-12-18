# B：AOP 与 Bean 获取统计设计

## 实现范围

2026-12-11 完成代理、责任链、统计和业务集成。2026-12-13 在 `feature-pqx` 合入 A 的 `b1e903f` 及本地 main 的维修状态后，补齐完整调用轨迹、运行时异常原实例传播与默认工厂集成验证。当前包含 A、B、C 的整合成果。

| 文件                                | 责任                                                      |
| ----------------------------------- | --------------------------------------------------------- |
| `aop/ProxyFactory`                | 显式创建代理或自动包装监控对象，收集实现及继承的接口      |
| `aop/MethodInterceptor`           | 统一拦截器接口                                            |
| `aop/MethodInvocation`            | 每次调用独立维护责任链位置，反射调用目标，解包原异常      |
| `aop/LoggingInterceptor`          | 开始、成功/失败及 finally 结束日志                        |
| `aop/TimingInterceptor`           | 使用 nanoTime 测量目标调用间隔，在 finally 输出耗时       |
| `metrics/MetricsBeanFactory`      | 装饰 BeanFactory，统计成功/失败并提供不可变快照           |
| `context/DefaultBeanFactory`（A） | 包级原始获取入口，委托 Context.lookup，不增加外部请求统计 |
| `context/MiniApplicationContext`  | 初始化、包装、缓存、接口注入、原对象销毁与外部统计边界    |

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
    Timer->>Timer: 输出 TIME start，记录起始 nanoTime
    Timer->>Target: 反射调用业务方法一次
    Target-->>Timer: 返回结果或抛出异常
    Timer->>Timer: finally 输出 elapsedNs
    Timer-->>Log: 结果或原异常
    Log->>Log: 输出 success 或 failed，finally 输出 end
    Log-->>User: 返回结果或原异常
```

无注解的方法使用空拦截器链，仍调用同一个目标对象。`InvocationTargetException` 被解包为原始业务异常。`equals`、`hashCode` 使用代理身份，`toString` 返回代理说明，不触发业务日志。

可用于最终报告的矢量图见 [AOP 正常与异常时序图](figures/figB1-aop-sequence.svg)。正常一次调用输出五条框架日志：LOG start、TIME start、TIME elapsedNs、LOG success、LOG end；测试目标另外向同一个记录器写入 target，能直接断言目标处于计时开始和结束之间且执行一次。异常路径将 success 换为 failed，并用 assertSame 检查原始 IllegalStateException。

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
    Metrics --> Factory[DefaultBeanFactory]
    Factory --> Resolve[Context.lookup 查找及创建对象]
    Resolve --> Dependencies[递归解析依赖]
    Dependencies --> Resolve
    Metrics --> Snapshot[成功数 失败数 总数快照]
```

统计只包住外部 `getBean(String)` 和 `getBean(Class)`，内部 `getOrCreate` 不经过装饰器。每次请求成功或失败各计一次，包含未启动、已关闭、找不到对象、类型不符、创建失败。读取快照、注册、启动、关闭及业务方法调用不计入请求。

恒等式：`totalRequests = successfulRequests + failedRequests`。快照使用已有 `BeanAccessStats` record，后续统计变化不影响旧快照。计数更新及读取同步，容器外部获取也保持原有同步边界。

A 的 b1e903f 已在 Context 构造器中接成 `new MetricsBeanFactory(new DefaultBeanFactory(context))`（代码使用字段分两步赋值）。B 复用该接入，不再重复包装，也不改 A 的 lookup、作用域和生命周期实现。当前默认工厂负责原始 lookup 委托，查找/创建算法仍在 Context 内；图中如实展示这一关系。

## 模式与设计决策

- **代理**：通过接口访问原对象，在业务执行前后增加统一行为。优点是不用在每个业务方法里重复日志和计时；代价是 JDK 代理要求接口。替代方案是类代理，但需要额外字节码支持，本项目不采用。
- **责任链**：每个拦截器通过 proceed 传给下一环。日志在外层、计时在内层，便于分别维护和扩展。每次调用新建链状态，不能把游标放进共享拦截器。简单替代方案是在一个 InvocationHandler 中写完全部逻辑，但扩展时容易混杂。
- **装饰器**：MetricsBeanFactory 实现与被包装对象相同的 BeanFactory 接口，仅增加统计。保持容器内部依赖解析不计数，避免一次外部获取因依赖数量而得到不同请求数。替代方案是在公共方法直接累加，但会将统计实现耦合到容器中。

## 测试与实际结果

2026-12-13 实测：Windows、Microsoft JDK 21.0.12.1、Maven 3.9.10、编译目标 release 21。设置 JAVA_HOME 后，使用现有用户依赖缓存离线执行完整清理、编译与验证：

```powershell
$env:JAVA_HOME = 'C:/Users/Cecilia/.jdks/ms-21.0.12.1'
mvn -version
mvn -o "-Dmaven.repo.local=$env:USERPROFILE/.m2/repository" clean verify
```

结果：**93 项，0 失败、0 错误、0 跳过，BUILD SUCCESS**。JDK 21 编译和运行均实际完成。历史上 JDK 25 下的 79 项记录不代表本次结果。本次使用执行权限允许访问 JDK 与已有用户 Maven 仓库；普通环境如有可用的默认仓库，可直接执行 `mvn clean verify`。离线命令需要依赖已缓存。

| 测试类                        | 条数              | 覆盖                                                                                               |
| ----------------------------- | ----------------- | -------------------------------------------------------------------------------------------------- |
| AopProxyTest                  | 7                 | 增加 T09 完整轨迹及目标一次、T10 运行时异常原实例及两层退出顺序                                    |
| ContextAopMetricsTest         | 11                | 自动代理、多接口单例、接口注入、作用域、异常与生命周期；新增默认工厂下两成功一失败及业务调用不计数 |
| MetricsBeanFactoryTest        | 1                 | 名称/类型两种获取、原异常、成功/失败计数、快照不可变                                               |
| VenueContainerWiringTest      | 4（既有测试增强） | T14/V02：业务结果、Qualifier、单例、注入、代理身份和五条日志顺序断言                               |
| LibrarySmsContainerWiringTest | 3（既有测试增强） | T18：短信渠道仍保留代理增强，借阅失败不发通知但仍记录耗时及失败                                    |

本轮 B 专项共 19 项（7 + 11 + 1），比前轮新增 3 项。B 完成时全量 93 项另含 A 的 10 项（其中默认工厂 1 项）、C 的业务 40 项、C 的容器接线 4 项及 D 的 20 项；D 随后补 2 条维修场景容器级集成验证，全员合并的最新一次 clean verify 为 95 项，见 README 与 `设计与验收.md`。业务演示的本轮运行记录见 README。

### T09—T13 精确映射

| 任务书编号 | 测试方法                                                                                                                                                                                                               | 断言                                                                                |
| ---------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| T09        | AopProxyTest.t09_recordsCompleteChainWithTargetExecutingOnce                                                                                                                                                           | LOG start → TIME start → target → TIME elapsedNs → success → LOG end，目标一次 |
| T10        | AopProxyTest.t10_runtimeFailureKeepsIdentityAndBothExitStepsInOrder                                                                                                                                                    | 原运行时异常同一实例，计时退出早于日志退出，目标一次                                |
| T11        | ContextAopMetricsTest.t11_concreteLookupAndInjectionReportInterfaceRequirement；t13_constructorInjectionUsesProxyAndDoesNotIncreaseExternalCount                                                                       | 具体类获取/注入明确失败，接口依赖获得代理且实际增强                                 |
| T12        | ContextAopMetricsTest.t12_defaultFactoryIntegrationCountsTwoSuccessesAndOneFailureOnly；MetricsBeanFactoryTest                                                                                                         | 两成功一失败得到 (3,2,1)，失败不被吞掉，快照不可变                                  |
| T13        | ContextAopMetricsTest.t13_constructorInjectionUsesProxyAndDoesNotIncreaseExternalCount；t12_defaultFactoryIntegrationCountsTwoSuccessesAndOneFailureOnly；prototypesHaveSeparateProxiesAndAreNotAutomaticallyDestroyed | 递归依赖不计数，单例代理一致，prototype 对象独立                                    |

### 本轮设计决策与 AI 核对

保留 A 的默认工厂接入，仅补充可观察的计时开始日志和集成证据，避免在 Context 再包装一层统计导致重复计数。对应业务测试的期望从每次四条日志改为五条，业务规则和通知次数不变。AI 协助修改代码和测试、整理本说明；执行了实际 JDK 21 clean verify，以断言和 Surefire 报告核对结果。

### 个人总结

本次项目中，我主要负责 AOP 和 Bean 访问统计，包括 JDK 动态代理、@Monitored 注解识别、日志与计时拦截器、业务异常传播，以及统计装饰器，并与成员 A 配合完成这些功能与 Context 的衔接。

在实现过程中，每次代理调用都会创建新的 MethodInvocation，按“日志外层、计时内层”的顺序执行，保证目标方法只执行一次。计时结束和日志退出逻辑放在 finally 中，使业务发生异常时也能执行收尾操作，同时将原始业务异常继续传给调用方。访问统计通过装饰器实现，只统计外部获取 Bean 的请求，不把内部递归解析依赖重复计入。

通过这部分工作，我对代理模式、责任链模式和装饰器模式有了更具体的理解。以前学习设计模式时，更多是在记类之间的关系，这次需要把它们接入容器，才发现调用顺序、异常处理和统计范围这些细节同样重要。与成员 A 对接时，我也体会到，提前确定接口和职责能减少后续修改。对 AI 辅助生成的代码，也不能只看能否运行，还需要结合调用过程和测试，确认它是否真正符合任务要求。

## 当前限制

JDK 代理仅增强通过代理接口发起的调用。原对象内部的自调用不经过代理，不会额外触发监控。日志目前使用 Consumer 输出；正式业务默认输出到控制台，测试输出到列表。耗时单位为纳秒，属于一次实际运行的测量值，不用于性能基准结论。Bean 获取次数与业务方法调用次数是两种含义，当前只实现任务约定的前者。
