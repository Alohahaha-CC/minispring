# D：场地登记、通知/审计与短信适配设计说明

本文件对应分工表中 D 的"代码责任：场地登记、通知/审计监听器、短信适配、业务装配、README、交付整合；
测试责任：T14、T16、T17，主负责 T18 联调；报告与图：模块依赖图、观察者/适配器说明、整合报告"。

当前进度（2026-12-13）：D 的业务及装配测试共 22 条通过，其中新增维修场景容器级集成验证 2 条（T18-D / L04）。
T14/V02 与 T18 的代理身份、日志/计时及异常路径断言已经补齐。JDK 21 下全量 clean verify 95 条通过，0 失败、0 错误、0 跳过。
本文件可作为最终 DOCX 的业务部分素材。

## 一、场地登记（demo-venue）

### 1. 需求与边界

一次登记输入 `activityId`（活动编号）、`room`（场地名称）、`leader`（负责人）。
输出一条回执，格式 `场地已登记:活动编号:场地名称`；同时保存 `活动编号:场地名称` 这条内存记录，并把**同一回执内容**发给负责人。
另提供 `getRegisteredCount()` 返回当前记录数量。不做审批、占用冲突、真实邮件、数据库与 UI。

### 2. 计算模型（输入 → 判断 → 状态变化 → 输出）

| 输入/状态         | 判断条件 | 状态变化                                       | 输出                                            |
| ----------------- | -------- | ---------------------------------------------- | ----------------------------------------------- |
| 三个参数均非空白  | 通过校验 | 追加一条 `activityId:room` 记录；通知记录 +1 | 返回 `场地已登记:activityId:room`             |
| 任一参数为空/空白 | 不通过   | 不写记录、不发通知                             | 抛 `IllegalArgumentException`（在写记录之前） |

不变式：**记录数 = 成功通知次数**。参数不合法时两者都不变，不会出现"记录已存但没有通知"的半成品状态。
实现上先校验全部参数再落库，这条顺序就是该不变式的保证。

### 3. 执行顺序与类职责

```
reserve(activityId, room, leader)            ← @Monitored，容器对外返回代理
  1 校验三个参数
  2 record = activityId + ":" + room
  3 store.save(record)                       ← 先保存记录
  4 receipt = "场地已登记:" + record          ← 再生成回执
  5 noticeSender.send(leader, receipt)       ← 发送模拟通知（内容与回执完全一致）
  6 return receipt                           ← 最后返回回执
```

| 类                                      | 职责                                                                                                         |
| --------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| `VenueOperations`                     | 对外接口：`reserve`、`getRegisteredCount`。只有接口才能做 JDK 动态代理，调用方也按接口获取               |
| `VenueService`                        | 唯一 public 构造器 `(VenueStore, @Qualifier("emailNotice") NoticeSender)`；`reserve` 上加 `@Monitored` |
| `VenueStore` / `InMemoryVenueStore` | 只负责按顺序保存记录、返回数量与只读快照；记录格式由业务层决定                                               |
| `NoticeSender`                        | 通知渠道接口（场地业务自有版本）                                                                             |
| `RecordingNoticeSender`               | 模拟渠道基类：记录渠道名、接收者、内容，提供 `deliveries()` / `count()` / `last()`                     |
| `EmailNoticeSender`                   | 注册名 `emailNotice`，场地登记的默认渠道                                                                   |
| `CampusNoticeSender`                  | 注册名 `campusNotice`，用来证明 `@Qualifier` 真的按名称选中，而不是"只有一个实现"                        |

`@Qualifier` 放在构造器参数上，容器按名称精确取依赖；两个渠道同时注册也不会歧义。
通知内容是回执原文，测试用记录器核对接收者、内容与次数，不依赖 `System.out.println`。

## 二、图书借阅的通知与审计（观察者）

- 问题：借阅成功后要发通知、写审计，业务不应知道有几个监听器，也不该依赖通知渠道。
- 结构：`LibraryEventBus`（`EventPublisher`）发布 `BookBorrowedEvent` 等事件；`NoticeListener` 与 `AuditListener` 各实现 `LibraryEventListener`。
- 分工：C 负责发布端（事件、总线、提交后发布的时序），D 负责两个具体观察者。事件携带读者、图书、借阅记录快照与发生时间，监听器不回查仓储。

```
NoticeListener：只处理 BORROWED → sender.send(reader.id(), "借阅成功:图书编号:书名:应还日期")
AuditListener ：任何事件 → 追加一行 "审计:类型:读者:图书:记录:时间"，不发消息、不抛业务异常
```

要点：

1. 两个监听器分开注册，"通知一次 + 审计一次"靠两个观察者实现，不在一个监听器里顺序调两段逻辑。
2. 归还、挂失事件只进审计，不发借阅通知；通知正文只由事件快照决定。
3. 观察者不抛异常当控制流：总线已做异常隔离，业务已提交不能因通知失败而回滚。
4. 收件人用读者标识（`Reader` 没有手机号字段），短信适配时把它当作手机号传入第三方组件，这是本项目的数据限制。

## 三、短信适配器（适配器模式）

- 问题：业务通知接口是 `NoticeSender.send(String recipient, String message)`，第三方组件是
  `LegacySmsClient.pushText(String phone, String text) : boolean`，签名、语义、失败表示都不兼容，而且第三方不可修改。
- 类：`SmsNoticeAdapter implements NoticeSender`，组合一个 `LegacySmsClient`。
- 关键映射：`send(recipient, message)` → `pushText(recipient, message)`；返回 `true` 正常结束，返回 `false` 抛
  `NotificationFailedException`（消息里带接收者与内容，便于定位）。
- 收益：变化被限制在适配层——新增短信渠道只加一个实现，`BorrowWorkflow`、`LibraryEventBus`、`NoticeListener` 都不用改；
  代价是多一层间接，并且布尔返回值被翻译成异常，调用方需要知道通知失败是运行时异常。
- 替代方案与取舍：直接让 `LegacySmsClient` 实现 `NoticeSender` 看似更省类，但等于修改第三方公开签名，
  并让业务接口反向依赖第三方类型，所以放弃。

`LegacySmsClient` 的类声明（`public final class`）与 `pushText(String, String) : boolean` 保持任务书原样，
没有 implements 业务接口。为验证"调用几次、发给谁、内容是什么"以及"返回 false 怎么办"，
该类内部保留了模拟网关自己的调用记录，并提供 `simulateFailure()/simulateSuccess()` 两个模拟开关；
它们不改变 `pushText` 的签名与返回类型，也不含任何适配逻辑。`SmsNoticeAdapterTest` 用反射断言了 `final` 与
`pushText` 的参数个数、参数类型、返回类型，防止以后有人"为了适配去改第三方"。

## 四、模块依赖（图见 `docs/figures/figD1-module-deps.png`）

![模块结构与依赖方向](figures/figD1-module-deps.png)

- 依赖只朝一个方向：`minispring-tests → demo-venue / demo-library → minispring-core`。
- `minispring-core` 只提供注解与 API，编译期看不到任何 demo 包；因此换业务、加业务都不用改框架。
- `demo-venue` 与 `demo-library` 互不依赖，通知接口各自定义一份，不把业务接口塞进 core。
- 测试模块以 test scope 依赖三个生产模块，框架测试与业务测试分目录，避免用业务跑通冒充框架正确。

观察者与适配器的协作见 `docs/figures/figD2-observer-adapter.png`：

![观察者与适配器](figures/figD2-observer-adapter.png)

## 五、容器装配（T14 / T18 已执行）

A 的容器（`MiniApplicationContext`、`Scope`、`BeanDefinition`）已合并进 main 并通过测试，
下面的装配现已由 `VenueContainerWiringTest`、`LibrarySmsContainerWiringTest`、`LibraryMaintenanceContainerWiringTest` 真实执行。
`@Monitored` 的代理与拦截器链由 B 完成，正常路径五条日志、失败路径 `failed` 的轨迹都已断言通过，不再有待执行项。

场地登记（V01、V02、T14）：

```java
try (MiniApplicationContext ctx = new MiniApplicationContext()) {
    ctx.register("venueStore", InMemoryVenueStore.class, ScopeType.SINGLETON);
    ctx.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
    ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
    ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
    ctx.start();

    VenueOperations ops = ctx.getBean(VenueOperations.class);   // 容器自动返回代理
    String receipt = ops.reserve("A-801", "教学楼201", "小林");
    // 已断言：回执、记录数 1、emailNotice 收到 1 条、"campusNotice" 0 条
    // 已断言：ctx.getBean(VenueOperations.class) == ops（singleton 同一实例，按类型与按名称一致）
    // 已断言：代理身份，LOG start → TIME start → TIME elapsedNs → LOG success → LOG end
}
```

图书借阅 + 短信渠道（L07、T18）：

```java
ctx.register("eventBus", LibraryEventBus.class, ScopeType.SINGLETON);
ctx.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
ctx.register("smsNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
// 其余仓储、日期来源、libraryService 见 C 的文档；装配入口在 start 后订阅监听器：
EventPublisher bus = ctx.getBean(EventPublisher.class);
bus.subscribe(new NoticeListener(ctx.getBean(SmsNoticeAdapter.class)));
bus.subscribe(new AuditListener());
// 已断言：借阅成功、pushText 恰好一次、收件人与正文正确、审计各一次、失败不触发
// 已断言：LibraryOperations 代理调用借阅，成功/失败路径均保留日志和计时
```

注意 `LibraryService` 的构造器参数类型是接口（`EventPublisher`、`ReaderRepository` 等），
注册的是具体实现类，容器按"实现类可赋值给接口"匹配即可，不需要额外配置。

## 六、测试与真实结果

命令（本机 JDK 21.0.2、Maven 3.9.16）：

```powershell
mvn -B clean test
```

| 测试类                                    | 条数 | 覆盖                                                                                                     |
| ----------------------------------------- | ---- | -------------------------------------------------------------------------------------------------------- |
| `VenueRegistrationTest`                 | 4    | V01 回执/记录/通知内容一致、`@Qualifier` 选中邮件渠道、两次登记累计、空参数不落库                      |
| `LibraryNoticeListenerTest`             | 5    | T16 成功各一次、失败都不触发、归还只进审计、换短信渠道不改流程、事件按 type 分流                         |
| `SmsNoticeAdapterTest`                  | 4    | T17 成功一次调用、false 抛明确异常、第三方签名未被改、空接收者不调网关                                   |
| `VenueContainerWiringTest`              | 4    | T14 容器装配：回执/记录/通知、Qualifier 选中邮件、singleton 同一实例、注入生效                           |
| `LibrarySmsContainerWiringTest`         | 3    | T18-D 容器装配图书 + 短信渠道：网关一次、失败不触发、组件单例                                            |
| `LibraryMaintenanceContainerWiringTest` | 2    | T18-D / L04 维修场景：借维修中图书时状态/记录/事件/通知/审计全不新增且失败轨迹完整；结束维修后可正常借出 |

本次运行结果：`Tests run: 95, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`（JDK 21、Maven 3.9.16）。
构成为 C 的图书业务 40 条、A 的容器与默认工厂 10 条、C 的 T18 接线 4 条、D 的 22 条、B 的 AOP 与统计 19 条。

两个业务演示也已实际运行（命令见 README），输出核对无误：

```text
回执：场地已登记:A-801:教学楼201
登记总数：1
内存记录：[A-801:教学楼201]
邮件通知次数：1，收件人：小林，内容：场地已登记:A-801:教学楼201
校内公告次数：0（说明 Qualifier 选中了邮件渠道）
```

## 七、已知限制与遗留事项

- **AOP 已接通**：V02/T14 的代理身份与日志/计时顺序，以及 T18 短信渠道下借阅成功/失败、借维修中图书失败的监控断言已通过。
  增强业务必须通过接口获取和注入；图书使用新增的 LibraryOperations，场地使用 VenueOperations。
  getBeanAccessStats 统计外部获取 Bean 的结果，不统计业务方法调用次数。
- **维修场景的联调责任已闭环**：维修状态本身由 C 在 `Book`/`BookState` 里实现（`sendToMaintenance` / `finishMaintenance`），
  D 不再手改业务状态机，只补容器级集成验证：借维修中图书走完整链路也不新增记录、事件、通知与审计，维修结束后可正常借出。
- 容器目前按"已注册实现类可赋值给参数类型"匹配依赖；`DateProvider` 这类函数式接口不能用 lambda 注册，
  必须提供有 public 无参构造器的具体类（演示与测试里各给了一个 `FixedDateProvider`）。
- 通知内容格式（`场地已登记:…`、`借阅成功:…`）由本实现约定，报告中需与测试断言保持一致。
- 收件人用读者/负责人标识代替真实手机号，`Reader` 没有联系方式字段。
- 只做同步通知，不做重试、异步消息或通知失败后的业务补偿；短信失败只让适配器抛异常。
- 数据全在内存，单线程演示，无并发控制与持久化。

## 八、个人总结

本次项目中，我主要负责场地登记业务、通知与审计监听器、短信适配器，以及两个业务的容器装配和最终交付整合，测试上负责 T14、T16、T17，主负责 T18 联调。

实现中，场地登记先用参数校验兜住“不合法就不落库”，让记录数与通知次数自然一致；借阅只在提交成功后发布事件，通知和审计监听器各自订阅、按类型分流；短信适配器组合包装不可修改的第三方组件，返回 false 时转成明确异常，并用反射测试固定住其签名未被改动。装配时用 Qualifier 选定渠道，业务对象必须通过接口获取，才能同时拿到注入和代理。

通过这部分工作，我对观察者模式和适配器模式的理解不再停留在类关系上。真正接进容器后才发现，事件里放什么、装配顺序如何影响结果这些细节同样关键。我也体会到，接口早一点定下来能省掉大量返工；测试更不能只看打印是否正常，结论要落在断言上。
