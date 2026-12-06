# D：场地登记、通知/审计与短信适配设计说明

本文件对应分工表中 D 的"代码责任：场地登记、通知/审计监听器、短信适配、业务装配、README、交付整合；
测试责任：T14、T16、T17，主负责 T18 联调；报告与图：模块依赖图、观察者/适配器说明、整合报告"。

当前进度：场地登记业务、通知与审计监听器、短信适配器已实现，配套业务测试真实运行通过（共 13 条，含 T16、T17）。
需要容器与代理的 T14、T18 尚未执行，原因与装配方案见第五节。本文件可直接作为最终 DOCX 的业务部分素材。

## 一、场地登记（demo-venue）

### 1. 需求与边界

一次登记输入 `activityId`（活动编号）、`room`（场地名称）、`leader`（负责人）。
输出一条回执，格式 `场地已登记:活动编号:场地名称`；同时保存 `活动编号:场地名称` 这条内存记录，并把**同一回执内容**发给负责人。
另提供 `getRegisteredCount()` 返回当前记录数量。不做审批、占用冲突、真实邮件、数据库与 UI。

### 2. 计算模型（输入 → 判断 → 状态变化 → 输出）

| 输入/状态 | 判断条件 | 状态变化 | 输出 |
|---|---|---|---|
| 三个参数均非空白 | 通过校验 | 追加一条 `activityId:room` 记录；通知记录 +1 | 返回 `场地已登记:activityId:room` |
| 任一参数为空/空白 | 不通过 | 不写记录、不发通知 | 抛 `IllegalArgumentException`（在写记录之前） |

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

| 类 | 职责 |
|---|---|
| `VenueOperations` | 对外接口：`reserve`、`getRegisteredCount`。只有接口才能做 JDK 动态代理，调用方也按接口获取 |
| `VenueService` | 唯一 public 构造器 `(VenueStore, @Qualifier("emailNotice") NoticeSender)`；`reserve` 上加 `@Monitored` |
| `VenueStore` / `InMemoryVenueStore` | 只负责按顺序保存记录、返回数量与只读快照；记录格式由业务层决定 |
| `NoticeSender` | 通知渠道接口（场地业务自有版本） |
| `RecordingNoticeSender` | 模拟渠道基类：记录渠道名、接收者、内容，提供 `deliveries()` / `count()` / `last()` |
| `EmailNoticeSender` | 注册名 `emailNotice`，场地登记的默认渠道 |
| `CampusNoticeSender` | 注册名 `campusNotice`，用来证明 `@Qualifier` 真的按名称选中，而不是"只有一个实现" |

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

## 五、容器装配方案（T14 / T18 待执行）

当前 `main` 上 `minispring-core` 只有注解与 API，A 的容器实现还在 `feature/container-a` 分支，B 的 AOP 尚未提交，
所以"容器创建对象 + 代理增强"的两条集成测试暂时无法真实运行。装配代码按下面的方式写，等 A、B 合并后直接跑。

场地登记（V01、V02、T14）：

```java
try (MiniApplicationContext ctx = new MiniApplicationContext()) {
    ctx.register("venueStore", InMemoryVenueStore.class, ScopeType.SINGLETON);
    ctx.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
    ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
    ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
    ctx.start();

    VenueOperations ops = ctx.getBean(VenueOperations.class);   // 拿到的是代理
    String receipt = ops.reserve("A-801", "教学楼201", "小林");
    // 断言：回执、记录数 1、emailNotice 收到 1 条、"campusNotice" 0 条
    // 断言：ctx.getBean(VenueOperations.class) == ops（singleton 同一代理）
    // 断言：拦截器轨迹 log-enter → timer-start → target → timer-end → log-exit
}
```

图书借阅 + 短信渠道（L07、T18）：

```java
ctx.register("eventPublisher", LibraryEventBus.class, ScopeType.SINGLETON);
ctx.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
ctx.register("smsNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
// 其余仓储、日期来源、libraryService 见 C 的文档；装配入口在 start 后订阅监听器：
EventPublisher bus = ctx.getBean(EventPublisher.class);
bus.subscribe(new NoticeListener(ctx.getBean(SmsNoticeAdapter.class)));
bus.subscribe(new AuditListener());
// 断言：借阅成功、pushText 恰好一次、收件人与正文正确、minispring-core 一行未改
```

注意 `LibraryService` 的构造器参数类型是接口（`EventPublisher`、`ReaderRepository` 等），
注册的是具体实现类，容器按"实现类可赋值给接口"匹配即可，不需要额外配置。

## 六、测试与真实结果

命令（本机 JDK 21.0.2、Maven 3.9.16）：

```powershell
mvn -B clean test
```

| 测试类 | 条数 | 覆盖 |
|---|---|---|
| `VenueRegistrationTest` | 4 | V01 回执/记录/通知内容一致、`@Qualifier` 选中邮件渠道、两次登记累计、空参数不落库 |
| `LibraryNoticeListenerTest` | 5 | T16 成功各一次、失败都不触发、归还只进审计、换短信渠道不改流程、事件按 type 分流 |
| `SmsNoticeAdapterTest` | 4 | T17 成功一次调用、false 抛明确异常、第三方签名未被改、空接收者不调网关 |

本次运行结果：`Tests run: 43, Failures: 0, Errors: 0, Skipped: 0`（含 C 已有 30 条），
`BUILD SUCCESS`。这是真实执行结果，失败项为零；尚未执行的 T14、T18 不计入通过。

## 七、尚未完成与已知限制

- T14（场地集成，含监控增强）、T18（容器联调）等 A 的容器合并、B 的 AOP 完成后补写并运行；
  V02"两次获取同一实例且代理增强正确"同属这一类。
- 没有写 `main` 演示入口：`new MiniApplicationContext()` 目前不存在，写了也编译不过，等容器合并后再加。
- 通知内容格式（`场地已登记:…`、`借阅成功:…`）由本实现约定，报告中需与测试断言保持一致。
- 收件人用读者/负责人标识代替真实手机号，`Reader` 没有联系方式字段。
- 只做同步通知，不做重试、异步消息或通知失败后的业务补偿；短信失败只让适配器抛异常。
- 数据全在内存，单线程演示，无并发控制与持久化。

## 八、个人总结（草稿，最终按真实情况改）

我负责场地登记、通知/审计监听器、短信适配和交付整合。动手前先跟 C 对了事件与通知接口，
确定"事件只带快照、监听器自己按类型分流、通知接口各业务各一份"，这样两边可以并行开发，联调时不用回头改类。

实现上有两点体会。一是把"参数不合法就不落库"这件小事放在 `reserve` 的最前面，记录数与通知次数就自动保持一致，
测试只需断言两个数字不变；二是适配器的价值不在多一个类，而在"第三方签名一个字没改"——
反射测试把这条约束固定下来，比在报告里口头声明可靠。

还没做完的是容器装配：T14、T18 需要 A 的容器和 B 的代理，目前只能把装配代码与断言先写在文档里，
等代码合并后再跑真实结果，不能提前写成"通过"。
