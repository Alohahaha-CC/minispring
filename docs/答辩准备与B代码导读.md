# 答辩准备与 B 代码导读

适用：2026-12-18 验收；按当前代码与已有设计说明整理。现场禁止 AI，本材料用于提前学习与排练；是否允许带纸质笔记以老师要求为准。准备目标：每人能够独立定位代码、解释正常及异常路径、指出测试证据。

## 1. 全组展示安排：主动讲解控制在 6 分钟

老师主要对照代码提问，10–15 分钟不应全部用来演讲。建议“6 分钟主动展示 + 4–9 分钟问答”，若老师直接提问，立即转问答，不强行走完流程。无需临时制作复杂 PPT，IDE、报告中的结构图和两个业务入口足够支撑展示。

| 时间 | 主讲 | 展示内容及代码 | 讲完应证明什么 |
|---|---|---|---|
| 0:00–0:30 | A 林心洁 | 项目目标、四模块依赖、四人分工 | 自制轻量容器支撑两个独立业务，core 不依赖业务 |
| 0:30–1:45 | A | MiniApplicationContext 的 register/start/createBean/resolveArguments | 惰性创建、构造器注入、Qualifier、作用域、生命周期 |
| 1:45–3:00 | B 彭乔茜 | ProxyFactory → MethodInvocation → 两个拦截器；MetricsBeanFactory | 接口代理、正常/异常顺序、外部获取统计边界 |
| 3:00–4:15 | C 田代文利 | LibraryService → AbstractCirculationWorkflow → BorrowWorkflow；策略、状态 | 学生14天/教师30天；先校验再修改，维修中拒借 |
| 4:15–5:30 | D 张欣博 | 两个入口的输出；LibraryEventBus、NoticeListener、SmsNoticeAdapter | 场地渠道选择；借阅通知/审计；第三方短信接口适配 |
| 5:30–6:00 | B 或 D | 测试结果、T09/T10/T12/T13 与维修集成测试位置 | 用断言说明正确性，明确已知限制 |
| 6:00 起 | 全员 | 按老师指定人员回答 | 每人都能跨模块追踪一条完整流程 |

建议由 D 统一操作演示电脑、提前固定 IDE 标签顺序，主讲者指明方法名；老师指定某人操作时由该人接手。每人主讲约 75 秒，避免一人包办。回答先给结论，再指方法与分支，最后指出测试；通常 20–40 秒回答一个问题，追问再展开。被点名者先答，不由负责人立即代答。

超时压缩：先保留场地正常演示、图书“正常借阅→重复借阅失败→归还”，短信只展示代码和已有输出。保留问答时间。老师要求详细介绍时再补挂失或维修，不逐个朗读十一处模式。

## 2. 所有人必须会讲的一条主线

这是 Java 21 的 Maven 多模块项目：core 提供容器、注解、代理与统计；两个 demo 分别依赖 core；测试模块验证三个生产模块。并没有引入 Spring 实现这些能力。

从入口开始：注册名称、实现类和作用域 → start 只切换状态 → 外部 getBean → 统计装饰器 → 原始工厂 → 查找 BeanDefinition → 根据作用域取缓存或创建 → 解析唯一 public 构造器依赖 → 创建目标 → Init → 必要时生成代理 → 返回并缓存最终对象 → 调用业务接口 → 拦截器链 → 业务流程 → 事件及监听器 → 返回 → close 逆序销毁单例原目标。

四个必须区分的概念：

- BeanDefinition 是“如何创建”的定义，不是实例；register 不创建对象。
- target 是原始业务对象；exposed 是对外暴露对象，可能是代理。
- getBean 是向容器获取对象；borrow/reserve 是调用已获取对象的方法，两者统计含义不同。
- 业务规则校验失败与通知失败不是同一阶段；本项目没有数据库事务或通用回滚机制。

## 3. B 的阅读路线：先理解调用，再读创建

以下文件路径均相对于项目根目录；在 IDE 中按类名搜索最快。

| 顺序 | 类与方法 | 阅读时必须能够回答 |
|---|---|---|
| 1 | annotation/Monitored | 运行时保留的方法注解；实现方法上标记，运行时反射判断 |
| 2 | aop/ProxyFactory.createProxy | newProxyInstance 的类加载器、接口数组、InvocationHandler 分别干什么 |
| 3 | aop/MethodInvocation.proceed | index 如何推进；何时真正调用目标；invoked 防止什么 |
| 4 | aop/LoggingInterceptor.invoke、TimingInterceptor.invoke | 谁在外层；正常与异常路径如何退出 |
| 5 | aop/ProxyFactory.wrapIfNeeded | 没注解直接返回目标；有注解收集接口并检查方法可通过接口调用 |
| 6 | context/MiniApplicationContext.createBean、resolveArguments、close | 初始化后才代理；依赖注入代理；缓存代理、销毁目标 |
| 7 | metrics/MetricsBeanFactory.measure；context/DefaultBeanFactory | 统计成功/失败，内部递归为什么不会多算 |
| 8 | AopProxyTest、ContextAopMetricsTest、MetricsBeanFactoryTest | 每个重要结论对应哪条可执行断言 |

### 3.1 代理的执行过程

以 `LibraryOperations ops = ctx.getBean(LibraryOperations.class)`、`ops.borrow(...)` 为例：

1. 容器返回实现 LibraryOperations 的 JDK 代理。这个代理不是 LibraryService 的子类。
2. 接口调用进入 InvocationHandler；按方法名和参数类型取得 target 上的实现方法。
3. 检查实现方法的 @Monitored；存在则选日志、计时链，不存在则选空链。
4. 每次调用 new MethodInvocation，保存本次 target、method、args、chain 与独立游标。
5. proceed 进入日志；日志再 proceed 进入计时；计时再 proceed 反射调用 target。
6. 返回时按嵌套调用反向退出。异常时计时 finally 先执行，日志 catch/finally 后执行。

正常：`LOG start → TIME start → target 一次 → TIME elapsedNs → LOG success → LOG end`。

异常：`LOG start → TIME start → target 抛异常 → TIME elapsedNs → LOG failed → LOG end`，随后调用者收到异常。

框架本身每次输出五条；测试记录器额外记录 target，轨迹是六项，不能说框架打印六条。未标记方法仍可通过代理调用，只使用空拦截器链。

### 3.2 三个容易被逐行问到的细节

`interceptors.get(index++).invoke(this)`：先取当前拦截器并推进游标，再进入它；其内部 proceed 才会访问下一项。游标放在每次新建的 MethodInvocation，连续调用不会沿用上次位置。共享拦截器只保存输出器，不保存本次游标。

`invoked`：链走完后只允许真正调用目标一次；重复推进到目标时明确报错。当前两个拦截器各调用一次 proceed，因此正常情况下目标执行一次。不能由此声称支持任意重试型拦截器。

`catch (InvocationTargetException e) { throw e.getCause(); }`：反射包装异常要解开，业务异常的身份才不会被反射包装取代。T10 的 assertSame 验证同一异常对象。JDK 代理还受接口 throws 声明约束：未在接口声明的受检异常可能被包装成 UndeclaredThrowableException；当前受检异常测试的接口声明了 IOException，不要声称任何异常永远无包装。

### 3.3 为什么日志在外、计时在内

链按 `List.of(new LoggingInterceptor(output), new TimingInterceptor(output))` 排序。日志覆盖整次增强调用，计时围绕后续链与目标调用，避免把日志外层的开始/成功/结束输出计入测量区间。使用 System.nanoTime 计算耗时差，不用于表示日历时间。同步通知监听器在业务方法内部执行，因此也计入这次业务耗时；它不是严格的纯业务核心耗时或性能基准。

计时输出在 finally，目标抛异常也会执行；日志 catch 记录失败后继续 throw，finally 输出结束。该保证以输出器正常工作为前提：自定义 Consumer 若抛异常，可能打断日志或掩盖原异常，当前没有日志故障隔离。

### 3.4 为什么缓存代理、销毁目标

`createBean`：constructor.newInstance → Init → wrapIfNeeded → 单例保存 target → 返回 exposed 给 Scope 缓存。下次按名称或任一已实现接口获取，得到同一单例代理。构造器解析使用 getOrCreate 返回的最终对象，所以被注入者也能触发 AOP。

`singletonTargets` 保存原对象，`initializedSingletons` 记录成功创建顺序；close 逆序对原对象执行 Destroy。生命周期方法未必在业务接口中，不能依靠业务代理执行。prototype 每次创建并增强，正常 close 不自动销毁它。

代理包装失败时容器尝试 Destroy 清理已初始化目标，再抛 BeanCreationException；失败创建不缓存。增强 Bean 按实现类获取/注入会因代理类型不兼容而明确失败，不提供原对象绕过增强。

### 3.5 统计装饰器：一定会算这道题

外部路径：`Context.getBean → MetricsBeanFactory.getBean → measure → DefaultBeanFactory.getBean → Context.lookup`。

内部路径：`resolveArguments → getOrCreate`，不再次调用公共 getBean，所以不进入统计装饰器。

假设 Consumer 依赖 Service，Service 又依赖 Repository：

| 操作 | 总数 | 成功 | 失败 |
|---|---:|---:|---:|
| 外部 getBean(Consumer.class)，自动创建三者 | 1 | 1 | 0 |
| 外部 getBean(Service 接口)，命中单例 | 2 | 2 | 0 |
| 调用 service 业务方法十次 | 2 | 2 | 0 |
| 外部 getBean("missing") 抛异常 | 3 | 2 | 1 |
| 读取快照 | 3 | 2 | 1 |

measure 中 delegate 正常返回才 successful++；捕获 RuntimeException 或 Error 时 failed++ 后原样抛出。总数按 successful + failed 计算。BeanAccessStats 是 record，每次返回新快照，旧快照不会跟着计数变化。未启动/已关闭时 getBean 的状态校验也发生在统计边界内，因此算失败；register/start/close 不计入。

measure 和快照读取都 synchronized，保证计数更新与读取一致；这不代表所有业务对象线程安全。演示业务按单线程设计。

## 4. B 的 75 秒讲稿（理解后换自己的表达）

“我负责 AOP 和 Bean 获取统计。AOP 用 JDK 接口代理实现，业务把 @Monitored 标在实现方法上。接口调用进入 ProxyFactory 的处理器后，先找到实现方法，再为这次调用创建 MethodInvocation。链里日志在外、计时在内，最后反射调用目标。正常和异常路径都会执行计时 finally；反射的 InvocationTargetException 会被解包，测试用 assertSame 验证运行时业务异常是同一实例。

和容器接入时，先初始化原对象，再生成代理；单例缓存代理，销毁保留的原对象，构造器依赖也注入代理。统计用 MetricsBeanFactory 装饰 BeanFactory，只包住外部获取，内部解析依赖直接走 getOrCreate。因此获取一个依赖多个对象的 Bean 仍只计一次，业务调用不会增加计数。对应 T09/T10 检查完整调用和异常轨迹，T12/T13 检查两成功一失败及依赖不重复计数。”

屏幕只需切三个位置：ProxyFactory.createProxy → MethodInvocation.proceed → MetricsBeanFactory.measure。Context 接入细节留给追问。

## 5. 跨模块问答：B 也必须能答

| 老师可能问 | 回答要点与定位 |
|---|---|
| 为什么不用 setter 注入？循环依赖怎么处理？ | 项目约定唯一 public 构造器，创建即具备依赖。creationPath 检查正在创建的名称并输出依赖链；选择拒绝循环，不实现提前暴露 |
| 同一接口有两个实现怎么办？ | 无 Qualifier 时按类型匹配得到多个候选就报歧义；构造器参数上用 Qualifier 指定名称，再检查类型兼容 |
| start 会创建所有对象吗？ | 不会，只把 NEW 切换到 RUNNING；getBean 才惰性创建。register 只允许 NEW |
| 单例和原型区别？ | SingletonScope 缓存最终对象，PrototypeScope 每次调用 creator；原型初始化但正常关闭时不自动销毁 |
| 学生教师借期如何扩展？ | BorrowPolicy 策略提供天数，PolicyRouter 按 ReaderType 选择；不是在借阅主流程里写一长串身份判断 |
| 状态和策略有何不同？ | 策略决定借多少天；BookState 决定当前图书能不能执行借、还、维修等操作以及状态迁移 |
| 模板方法体现在哪里？ | AbstractCirculationWorkflow.execute 是 final，固定加载→校验→修改并记账→发布事件；子类覆盖步骤 |
| 所有 workflow 都由容器注入吗？ | 不是。LibraryService 的仓储、事件发布器、日期源由容器注入；策略路由和三个 workflow 在该服务构造器内创建。不要说所有对象都由容器创建 |
| 为什么重复借或维修中借阅不会发成功通知？ | BorrowWorkflow.validateRules 在变更和发布事件之前拒绝；NoticeListener 只消费成功 BORROWED 事件，失败方法仍走 AOP 的计时和失败日志 |
| 归还也会发借阅通知吗？ | 不会；NoticeListener 只处理 BORROWED，AuditListener 记录各种已发布事件 |
| 短信 false 后借阅会回滚吗？ | SmsNoticeAdapter 抛 NotificationFailedException；LibraryEventBus 捕获监听器 RuntimeException、记录并继续其他监听器。业务状态和借阅记录已修改，不回滚，方法可能仍成功并打印 AOP success |
| 事件是异步吗？ | 同步，按订阅顺序回调；CopyOnWriteArrayList 不等于异步。总线只隔离 RuntimeException，不能说吞掉所有 Throwable |
| 适配器和装饰器怎么区分？ | 短信适配器将不同接口 pushText 转成 send；统计装饰器保持同一 BeanFactory 接口并增加计数；代理控制对 target 的访问和增强 |
| 为什么两个 demo 都有 NoticeSender？ | 两业务互不依赖；通知属于各自业务，不强塞 core。类名相同但包不同 |
| final 的 LibraryService 还能代理？ | 能；JDK 代理实现接口，不继承目标类。无接口则无法用当前方案增强 |
| 实现对象内部 this 调用监控方法呢？ | 不经过代理，不能额外触发拦截器。只有通过代理入口的调用受增强 |
| 只把注解标在接口上会增强吗？ | 当前按实现 Method 检查注解，接口单独标注不作为增强依据 |
| 有没有数据库事务、自动扫描、真实短信？ | 没有；内存仓储、显式注册、模拟通知。扩展方向可讨论，不能说已经实现 |

特别注意“失败不留痕”的范围：已验证的是规则校验失败等具体路径，不是任意中途异常都具备事务回滚。场地服务也是先保存再通知，若通知实现随后抛错，并无通用回滚；不要将文档中的成功演示不变式扩大成所有故障下都成立。

## 6. 测试证据与演示命令

测试根目录：`minispring-tests/src/test/java/edu/course/tests/`。

| 证据 | 打开的测试方法/类 | 要看什么 |
|---|---|---|
| T09 | framework/AopProxyTest.t09_recordsCompleteChainWithTargetExecutingOnce | 完整六项轨迹含 target，目标执行一次 |
| T10 | framework/AopProxyTest.t10_runtimeFailureKeepsIdentityAndBothExitStepsInOrder | assertSame、计时退出先于日志退出 |
| T11 | framework/ContextAopMetricsTest.t11_concreteLookupAndInjectionReportInterfaceRequirement | 按实现类获取和注入明确失败 |
| T12 | framework/ContextAopMetricsTest.t12_defaultFactoryIntegrationCountsTwoSuccessesAndOneFailureOnly | (total, successful, failed) = (3,2,1)，业务调用不计数 |
| T13 | framework/ContextAopMetricsTest.t13_constructorInjectionUsesProxyAndDoesNotIncreaseExternalCount | 依赖是代理、实际增强、内部依赖不计数 |
| 统计快照 | framework/MetricsBeanFactoryTest | 名称/类型两入口、失败原异常、旧快照不变 |
| 跨模块 | integration/LibraryMaintenanceContainerWiringTest | 维修拒借不增加状态变更、记录、事件、通知、审计，失败增强轨迹完整 |

历史记录：B 专项 19 条（7+11+1）；B 阶段曾全量 93 条；最终文档记录 95 条（补了两条维修集成）。个人测试贡献与跨模块协助有重叠，别把各说明中所有提到的测试简单累加。

本次复核（2026-12-17）：JDK 21，离线 `mvn verify` 实际执行 95 条，0 失败、0 错误、0 跳过，BUILD SUCCESS；本次没有执行 clean。两个现有业务入口也实际运行成功。首次在受限执行环境中编译出现资源关闭错误，允许访问本机 JDK 与缓存依赖后原命令通过，无需改业务源码。

本机 PowerShell（项目根目录；离线依赖须已缓存）：

```powershell
$env:JAVA_HOME = 'C:/Users/Cecilia/.jdks/ms-21.0.12.1'
$env:Path = "$env:JAVA_HOME/bin;" + $env:Path
mvn -version
mvn -o "-Dmaven.repo.local=$env:USERPROFILE/.m2/repository" clean verify
java -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.venue.app.VenueApplication
java -cp "demo-library/target/classes;minispring-core/target/classes" edu.course.library.app.LibraryApplication
```

现场优先运行已编译的两个 main；不要在展示时间里下载依赖。提前跑完整构建并保留输出或截图作为备用，但老师要求重跑时应能实际执行。图书演示固定日期是 2026-12-09，所以学生应还 2026-12-23，教师应还 2027-01-08，与验收当天日期无关。纳秒耗时每次不同，不背具体数字。

## 7. 今晚到明早的排练清单

建议今晚用约 2 小时，各人同时准备自己的代码，最后共同排练。

| 用时 | 全组安排 | B 的具体任务 |
|---|---|---|
| 0–15 分钟 | 一起走场地与借阅入口，确认每一步负责类 | 口述 getBean 路径和接口调用路径，不混淆统计与 AOP |
| 15–45 分钟 | 每人读实现及对应测试 | 按第3节路线读代码，手画正常与异常调用顺序 |
| 45–65 分钟 | 各讲自己的部分，其他三人追问 | 75秒讲稿；指出 index++、getCause、finally、统计边界 |
| 65–85 分钟 | 交叉抽问，禁止只问自己的模块 | B 回答借阅规则、通知失败、Qualifier、生命周期 |
| 85–100 分钟 | 按6分钟方案计时排练一次 | 不看讲稿，只看IDE；超过时间删细节，不加速念稿 |
| 100–120 分钟 | 每人随机答两题，修补不会的地方；检查报告交付 | 找出证据再回答，不能把计划和已实现混在一起 |

明早提前20分钟：确认四人到齐；在展示电脑运行两入口；确认JDK/离线依赖；打开固定代码标签；确认最终报告、签名贡献率与打包。最终报告需按本人实际贡献填写，分工说明中的“待确认”不能自动当作签名完成。

进入答辩前关闭 ChatGPT/Codex 和 IDE AI 插件等辅助入口。排练至少做一轮完全不用 AI、不看答案的口试。笔记是否可带以老师要求为准。

## 8. B 的闭卷自测（先答再回看）

1. 在 IDE 中找到 newProxyInstance，说出三个参数和处理器如何找到实现方法。
2. 不看材料，写出正常/异常两条轨迹，说明 finally 的退出顺序。
3. 删掉 new MethodInvocation、改共享一个对象会出什么问题？为什么游标不能共用？
4. 为什么反射异常要 getCause？assertSame 比只查异常类型多证明了什么？
5. 外部获取一个有三层依赖的单例，再命中缓存一次，再失败一次，算出统计。
6. 哪两行路径能证明构造器注入代理、内部依赖不计数？
7. 为什么 Destroy 用 target 而不是 exposed？原型如何处理？
8. 短信失败时，为什么适配器抛异常，AOP 最终仍可能记 success？
9. 为什么不能说本项目支持事务回滚或所有 Bean 线程安全？
10. 如果只能展示一个测试，选择 T09 还是 T12？先说你要证明的结论，再选证据。

达标标准：前七题都能在30–45秒内回答并定位方法；后三题能说清责任边界。卡住时回到代码跟一次具体输入，不继续背抽象模式名称。
