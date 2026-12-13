# C：图书借阅业务设计与实现说明

本文件对应分工表中 C 的"代码责任：借阅/归还、学生教师策略、图书状态、模板方法、记录与事件发布；
测试责任：T15，配合 T16、T18；报告与图：图书规则、计算模型、业务模式说明"。
可直接作为最终报告第三部分（业务设计）的素材，图与 DOCX 排版由整合人统一处理。

实现全部位于 `demo-library`，测试位于 `minispring-tests` 的 `business` 与 `fixtures` 包。
业务层只依赖 `demo-library` 内部接口与 JDK，不依赖 `minispring-core` 之外的任何模块，因此可以在容器完成前独立测试。

## 一、领域模型

| 类型 | 职责 | 关键方法 |
|---|---|---|
| `domain.Reader` | 读者（不可变）：编号、姓名、类型 | `id()`、`type()` |
| `domain.ReaderType` | 学生 / 教师 | `label()` |
| `domain.Book` | 图书：编号、书名、作者与**当前状态对象** | `borrow()`、`returnBack()`、`reportLost()`、`sendToMaintenance()`、`finishMaintenance()`、`snapshot()`、`status()` |
| `domain.BookStatus` | 可借 / 已借出 / 维修中 / 已遗失 | `label()` |
| `domain.LoanRecord` | 借阅记录（不可变）：借出日、应还日、归还日、状态 | `borrowed(...)`、`returned(date)`、`lost()`、`overdue(today)`、`overdueDays(today)` |
| `domain.LoanStatus` | 借出中 / 已归还 / 已遗失 | `label()` |
| `domain.DateProvider` | 业务日期来源，便于固定日期测试 | `today()` |
| `store.*Repository` | 读者、图书、借阅记录的仓储接口与内存实现 | `save`、`findById`、`findActiveByBook`、`findByReader` |

异常统一继承 `domain.LibraryException`：`ReaderNotFoundException`、`BookNotFoundException`、
`BookStateException`（消息固定含"图书[x]当前状态为…，不能…"）、`LoanNotFoundException`。
参数为空抛 `IllegalArgumentException`，业务冲突抛 `LibraryException` 家族，两类错误边界清晰。

![图 3 图书业务类关系图](figures/fig3-business-classes.png)

<center>图 3　图书业务类关系图（按包分组；矢量源 figures/fig3-business-classes.svg）</center>

## 二、图书业务规则

| 编号 | 规则 | 违反时行为 |
|---|---|---|
| R1 | 只有"可借"图书能借出 | `BookStateException`，状态不变 |
| R2 | 借期由读者策略决定：学生 14 天、教师 30 天 | 无策略时 `LibraryException`，状态不变 |
| R3 | 借阅成功：图书转"已借出"、生成"借出中"记录、发布 1 次借阅事件 | — |
| R4 | 借阅失败：不改状态、不写记录、不发事件 | 由模板方法顺序保证 |
| R5 | 只有"已借出"图书能归还 | `BookStateException`，状态不变 |
| R6 | 只有借阅人本人能归还（或挂失） | `LibraryException`，状态与记录不变 |
| R7 | 归还成功：图书转"可借"、同一记录置"已归还"并写归还日、发布 1 次归还事件 | — |
| R8 | 只有借出中的图书能挂失；挂失后图书与记录进入"已遗失"终态 | `BookStateException` |
| R9 | 未登记读者/图书：`ReaderNotFoundException` / `BookNotFoundException` | 不产生任何副作用 |
| R10 | 只有"可借"图书能送修；"维修中"拒绝借阅、归还与挂失；维修结束回到"可借" | `BookStateException`，状态不变 |

对照任务书：R1 / R3 / R4 对应 B02—B04，R10 对应 B02 的 `MAINTENANCE` 与 B04 的"借维修中图书必须拒绝"，
R5 / R7 对应 B05，R3 的事件部分对应 B06；R8（挂失）是本组在任务书之外保留的扩展，已标注不占用验收编号。

## 三、计算模型

```text
应还日期  dueDate      = borrowDate + policy.loanDays(readerType)
学生: dueDate = 借出日 + 14 天；教师: dueDate = 借出日 + 30 天

是否逾期  overdue(t)   = (status == BORROWED) ∧ (t > dueDate)      // 应还日当天不算逾期
逾期天数  overdueDays  = max(0, t - dueDate)   （按自然日计，ChronoUnit.DAYS）
```

例子（逾期用例使用的固定日期）：学生 2026-03-02 借出 → 应还 2026-03-16；
2026-03-16 当天 `overdue=false`、逾期 0 天；2026-03-22 逾期 6 天。

不变量：**同一本书在任意时刻最多只有一条"借出中"记录**（由 R1 状态校验保证，仓储层未加唯一约束）。

图书状态迁移（`MAINTENANCE` 为任务书 B02 必做状态，`LOST` 为本组保留的挂失终态）：

```text
AVAILABLE  --borrow-->           BORROWED
BORROWED   --returnBack-->       AVAILABLE
BORROWED   --reportLost-->       LOST（终态）
AVAILABLE  --sendToMaintenance--> MAINTENANCE
MAINTENANCE--finishMaintenance--> AVAILABLE

拒绝路径（状态均保持不变）：
AVAILABLE   --returnBack / reportLost / finishMaintenance--> 拒绝
BORROWED    --borrow / sendToMaintenance / finishMaintenance--> 拒绝
MAINTENANCE --borrow / returnBack / reportLost / sendToMaintenance--> 拒绝
LOST        --任意操作--> 拒绝
```

![图 1 图书状态迁移图](figures/fig1-book-state.png)

<center>图 1　图书状态迁移图（状态模式；矢量源 figures/fig1-book-state.svg）</center>

借阅一次的执行序列（可直接画成业务时序图）：

```text
LibraryService.borrow(readerId, bookId)
  └ BorrowWorkflow.execute                       ← 模板方法，步骤顺序固定
      1 加载读者（不存在 → ReaderNotFoundException）
      2 加载图书（不存在 → BookNotFoundException）
      3 取业务日期 today
      4 validateRules：图书必须 AVAILABLE + 能取到策略
      5 applyChange ：book.borrow() → 生成 LoanRecord → records.save
      6 publishEvent：EventPublisher.publish(BookBorrowedEvent) → 通知/审计监听器
```

![图 2 借阅执行时序图](figures/fig2-borrow-sequence.png)

<center>图 2　借阅执行时序图（模板方法 + 状态迁移 + 事件发布；矢量源 figures/fig2-borrow-sequence.svg）</center>

## 四、模式应用说明

### 1. 策略（C：`policy`）

- 问题：借期随读者类型变化，若在借阅流程里写 `if (type == 学生) 14 else 30`，新增类型必须改流程。
- 类：`BorrowPolicy`（接口）、`StudentPolicy`（14 天）、`TeacherPolicy`（30 天）、`PolicyRouter`（按 `ReaderType` 路由）。
- 关键方法：`loanDays()`、`PolicyRouter.policyFor(Reader)`。
- 执行例子：教师借 `B001` → 路由取到 `TeacherPolicy` → 应还日 = 借出日 + 30。
- 收益：新增类型只加一个实现并在路由注册；代价：多一层间接，策略集合需要显式装配。
- 替代方案：枚举内置天数（简单但扩展要改枚举与流程）、`Map<ReaderType, Integer>`（丢失策略行为扩展点）。
- 测试证据：`BorrowPolicyTest`（14/30、按类型路由、缺策略报错、重复/空注册报错）。

### 2. 状态（C：`state`）

- 问题：图书能否借/还/挂失/送修取决于当前状态，散落的 `if` 会重复且容易漏判。
- 类：`BookState`（接口）+ `AvailableState`、`BorrowedState`、`MaintenanceState`、`LostState`（无字段单例）。
- 关键方法：`borrow(Book)`、`returnBack(Book)`、`reportLost(Book)`、`sendToMaintenance(Book)`、`finishMaintenance(Book)`；允许时返回下一状态，禁止时抛异常。
- 执行例子：维修中的图书点"借阅" → `MaintenanceState.borrow` 抛 `BookStateException`，`Book.state` 未被改写；
  这条就是任务书 L04 的业务依据，借阅流程里没有任何"维修"字样。
- 收益：规则集中在各状态类，新增状态不改 `Book`；代价：类数量增加，状态对象需保持无状态。
- **已知耦合**：`domain` 与 `state` 两个包互相引用 —— `Book` 持有 `BookState` 字段，状态对象又接收 `Book` 作参数。
  这是状态模式的固有结构（见 图 3），收益是 `Book` 里没有任何 `if/else`，判断全部下沉到四个状态类。
- 替代方案：枚举 + `switch`（状态少时更短，但分支会随操作数相乘增长）。
- 测试证据：`BookStateTest`（15 条，含"维修中拒绝借阅/归还""维修结束回到可借""遗失终态""快照不随原书变化"）。

### 3. 模板方法（C：`workflow`）

- 问题：借阅、归还、挂失的骨架相同（加载 → 校验 → 改状态记账 → 发事件），各写一遍会漂移。
- 类：`AbstractCirculationWorkflow<R>` + `BorrowWorkflow`、`ReturnWorkflow`、`LostReportWorkflow`。
- 关键方法：`final execute(readerId, bookId)`；子类只覆盖 `validateRules`、`applyChange`、`publishEvent`。
- 执行例子：归还流程未改一行骨架代码，就直接获得"先校验后变更""失败不落库"的保证。
- 收益：顺序与失败语义只有一处实现；代价：子类受固定步骤约束，特殊需求要新增钩子。
- 替代方案：三个独立服务（重复代码）、责任链（对固定顺序的业务过重）。
- 测试证据：`LibraryBorrowReturnTest` 的"失败无副作用"用例、`LibraryEventPublishTest` 的"提交后送达"用例。

### 4. 观察者（C 发布端 / D 监听器实现）

- 问题：借阅成功后要发通知、写审计，业务不应知道有几个监听器、也不应依赖通知模块。
- 类：`LibraryEvent`（sealed）+ `BookBorrowedEvent`、`BookReturnedEvent`、`BookLostEvent`；`LibraryEventListener`；`EventPublisher` 与 `LibraryEventBus`。
- 关键方法：`subscribe` / `unsubscribe` / `publish`、`onEvent(LibraryEvent)`。
- 执行例子：业务提交后发布 1 次事件 → D 的通知监听器发短信、审计监听器写日志，各 1 次。
- 收益：业务与通知解耦，可动态增减监听器；代价：事件同步发布，监听器耗时会计入业务调用。
- 设计决策：**单个监听器抛异常时只记录日志并继续其余监听器，不向上传播**。事件在业务提交后发布，此时无法回滚；
  若把监听器异常抛给调用方，会出现"业务已成功却被报告为失败"。代价是通知失败需监听器自行记录。
- 第二个设计决策：**事件持有 `book.snapshot()` 的副本，而不是图书实例本身**。`Book` 是可变的，
  借出事件发出后若再归还，同一实例的状态就变了；不拷贝的话，监听器稍后读 `event.book().status()`
  看到的会是"可借"，与事件发生时的"已借出"不符。快照的代价是每次发布多一个小对象。
- 测试证据：`LibraryEventPublishTest`（6 条：每个监听器各 1 次、失败不发、异常隔离、退订、提交后送达、快照不随原书变化）。

## 五、给 D 的接口契约与装配约定

C 已交付 D 可直接使用的以下类型：

| 建议 Bean 名称 | 类型 | 构造依赖 |
|---|---|---|
| `readerRepository` | `store.ReaderRepository` → `InMemoryReaderRepository` | 无参 |
| `bookRepository` | `store.BookRepository` → `InMemoryBookRepository` | 无参 |
| `loanRecordRepository` | `store.LoanRecordRepository` → `InMemoryLoanRecordRepository` | 无参 |
| `libraryEventBus` | `event.EventPublisher` → `LibraryEventBus` | 无参 |
| `dateProvider` | `domain.DateProvider` → `SystemDateProvider` | 无参 |
| `libraryService` | `service.LibraryService` | 上述 5 个 Bean，按类型注入 |

约定：

- `LibraryService` 只有**一个 public 构造器**，参数全部是可直接注册的 Bean；策略与三条流程在服务内部装配，
  容器不需要处理集合参数。
- 监听器由装配阶段注册：`eventBus.subscribe(new NoticeListener(...))`、`eventBus.subscribe(new AuditListener(...))`，
  两个监听器各自实现 `LibraryEventListener`，按 `event.type()` 分流即可。
- 事件携带 `reader`、`book`、`loan` 快照与 `occurredAt`，监听器不必回查仓储；如需查最新状态再用 `LibraryService.findActiveLoan`。
- 数据初始化建议放在 `app` 装配类：`readerRepository.save(new Reader(...))`、`bookRepository.save(new Book(...))`。

### 5.1 监听器写作示例（供 D 实现 T16 参考）

以下代码只是**文档示例**，没有编译进仓库，包名、类名、通知接口按 D 的 `listener` / `notification` 包自行落地。

先看待发布的事件能拿到什么：

| 事件类 | `type()` | `loan().status()` | 典型用途 |
|---|---|---|---|
| `BookBorrowedEvent` | `BORROWED` | 借出中 | 借阅成功通知、审计"借出" |
| `BookReturnedEvent` | `RETURNED` | 已归还（`returnDate` 非空） | 归还确认通知、审计"归还" |
| `BookLostEvent` | `LOST` | 已遗失 | 挂失通知、审计"遗失" |

通知监听器（短信适配器由 D 在 `notification` 包提供，这里用 `NoticeSender` 代表其接口）：

```java
public final class NoticeListener implements LibraryEventListener {

    private final NoticeSender sender;   // D：SmsNoticeAdapter 组合 LegacySmsClient 后实现

    public NoticeListener(NoticeSender sender) {
        this.sender = sender;
    }

    @Override
    public void onEvent(LibraryEvent event) {
        String who = event.reader().name();
        String book = "《" + event.book().title() + "》";
        switch (event.type()) {
            case BORROWED -> sender.send(who + " 借阅" + book + "，应还日期 " + event.loan().dueDate());
            case RETURNED -> sender.send(who + " 已归还" + book);
            case LOST -> sender.send(who + " 挂失" + book);
        }
    }
}
```

审计监听器（只记录，不抛异常）：

```java
public final class AuditListener implements LibraryEventListener {

    private final List<String> lines = new CopyOnWriteArrayList<>();

    @Override
    public void onEvent(LibraryEvent event) {
        LoanRecord loan = event.loan();
        lines.add(String.format("%s | %s | 读者 %s(%s) | 图书 %s | 记录 %s | 应还 %s | 归还 %s",
                event.occurredAt(), event.type().label(), event.reader().id(), event.reader().type().label(),
                event.book().id(), loan.id(), loan.dueDate(),
                loan.returnDate() == null ? "-" : loan.returnDate()));
    }

    public List<String> lines() {
        return List.copyOf(lines);
    }
}
```

装配与订阅（容器顺序：先注册、start、取 Bean、再订阅，最后才执行业务）：

```java
ApplicationContext ctx = new MiniApplicationContext();          // A/B 提供的实现
ctx.register("readerRepository", InMemoryReaderRepository.class, ScopeType.SINGLETON);
ctx.register("bookRepository", InMemoryBookRepository.class, ScopeType.SINGLETON);
ctx.register("loanRecordRepository", InMemoryLoanRecordRepository.class, ScopeType.SINGLETON);
ctx.register("libraryEventBus", LibraryEventBus.class, ScopeType.SINGLETON);
ctx.register("dateProvider", SystemDateProvider.class, ScopeType.SINGLETON);
ctx.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
ctx.start();

LibraryEventBus bus = ctx.getBean(LibraryEventBus.class);
bus.subscribe(new NoticeListener(smsAdapter));
bus.subscribe(new AuditListener());

LibraryOperations library = ctx.getBean(LibraryOperations.class); // B 接入 JDK 代理后按接口获取
library.borrow("S001", "B001");    // 通知、审计各被调用一次
```

四条注意事项：

1. **监听器不要抛异常当控制流**。总线会隔离异常（只记一行日志并继续回调其他监听器），借阅照样算成功；需要记录失败就在监听器内部处理。
2. **事件是快照**，不要拿 `event.book()` 去改状态；要查最新状态用 `LibraryService.findActiveLoan(bookId)` 或 `findBook`。
3. **一次事件送达所有监听器**，"通知一次 + 审计一次"靠注册两个监听器实现，别在同一个监听器里重复发送。
4. **订阅在装配阶段完成**，业务运行期不要动态增删监听器；容器中 `EventPublisher` 与 `LibraryEventBus` 是同一实例，才能保证订阅生效。

T16 可直接照这三条断言写：成功操作后每个监听器各收到 1 次事件、失败操作后事件数为 0、监听器抛异常时业务仍成功且其他监听器仍收到；
我的 `LibraryEventPublishTest` 已按这个口径写过一遍，可当作对照。

### 5.2 在容器中的装配验证（T18 的 C 侧）

上面 5.1 是纸面契约，本节是把它跑通的证据：`LibraryContainerWiringTest`（`minispring-tests/.../tests/integration/`）用 A 的 `MiniApplicationContext` 真正创建并注入整套业务，4 条测试覆盖：

| 测试 | 证明了什么 |
|---|---|
| `containerAssemblesLibraryService` | 五个依赖 Bean 加业务外观可被反射装配；重复取 Bean 是同一单例；借出后日期来自注入的 `DateProvider`、状态为已借出、记录落库 |
| `listenerSubscribedThroughContainerReceivesEvents` | 监听器通过容器取出的 `EventPublisher` 订阅后，能收到借阅与归还事件，且事件携带的状态是提交后的快照 |
| `failedOperationLeavesStateUnchanged` | 容器装配下，被拒绝的归还不改状态、不写记录、不发事件（模板方法的"全有或全无"在真实装配下依然成立） |
| `duplicateImplementationIsRejected` | 同类型注册两个实现时容器报歧义并列出候选 Bean，不会静默挑一个 |

装配时踩到的三条约束，D 接 T18 时同样适用：

1. **每个 Bean 必须恰好一个 public 构造器**。`LibraryService` 天然满足；如果后续给业务类加第二个构造器，容器会直接拒绝，而不是挑一个用。
2. **构造器参数按类型注入，同类型只能有一个实现**。`DateProvider`、`EventPublisher`、三个仓储各注册一个即可，**不需要 `@Qualifier`**；一旦注册重复（比如同时放了 `SystemDateProvider` 和固定日期实现），取 Bean 时会抛 `BeanCreationException` 并列出候选名。
3. **接口不能注册 lambda**。容器按"具体类 + 无参构造器"实例化，`DateProvider` 虽然标了 `@FunctionalInterface`，也必须提供一个无参构造的实现类（测试里的 `FixedDateProvider`、生产里的 `SystemDateProvider`）。

推荐装配顺序（与 5.1 一致）：先注册五个依赖，再注册 `LibraryService`，全部 `SINGLETON`，然后 `start()`，最后才 `getBean`。注意 `register` 只能在 `start()` 之前调用，运行期注册会被拒绝。

D 已按本节完成装配：`LibraryApplication` 里 8 个 Bean 全部单例注册，通知走 `SmsNoticeAdapter`、审计单独订阅，直接 `java -cp` 运行输出与 L01 / L03 / L05 / L07 的预期一致（学生应还 +14、教师 +30、重复借阅被 `BookStateException` 拒绝、归还后回到 AVAILABLE）；容器版的断言见 `LibrarySmsContainerWiringTest` 3 条。

B 接入 JDK 代理后增加一条约束：`borrow` / `returnBook` / `reportLost` 标了 `@Monitored`，容器返回的是接口代理，**必须按 `LibraryOperations` 取 Bean**；`getBean(LibraryService.class)` 会抛 `BeanCreationException` 并提示"这是 JDK 代理，请按接口获取"。代理不改变业务语义，测试输出里能看到 `[LOG] start borrow → [TIME] borrow elapsedNs=… → [LOG] success borrow` 的固定顺序，业务失败时记的是 `failed returnBook: LibraryException` 且不吞异常。

## 六、测试与真实结果

环境：Windows 11、JDK 25（`javac --release 21`）、Maven 3.9.16、JUnit 5.11.4，本地仓库离线解析。

命令与结果：

```text
# 业务分支（td-branch，仅 C 的业务与测试）
mvn -B clean verify
Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS（minispring-core / demo-venue / demo-library / minispring-tests 全部 SUCCESS）

# 接入 A 的容器后（test/c18-container-wiring，含 A 的 9 条容器测试与 C 的 4 条集成测试）
mvn -B clean verify
Tests run: 43, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

# 全员合并后（main 7e758fb，含 A 的容器、D 的场地与通知适配、两个演示）
mvn -B clean verify
Tests run: 63, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

# B 接入 AOP 与统计后（main dbeed7d）
mvn -B clean verify
Tests run: 79, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS

# 补 MAINTENANCE 状态、按任务书重排 L01—L05 并修正事件快照后（feature/library-maintenance-c）
mvn -B clean verify
Tests run: 89, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

89 条的构成：本人 44 条（业务 40 + T18 接线 4）、A 的容器 9 条、D 的场地/通知/适配/装配 20 条、B 的 AOP 与统计 16 条。
本人这部分全绿，且与 D 的监听器、B 的代理联跑无冲突——接入代理后原有断言一条没改语义。

A/B 随后合入默认工厂拆分与专项增强、D 补齐维修场景容器级集成后，全员合并的最新一次 clean verify 为 95 条
（本人 44 条不变，A 10 条、B 19 条、D 22 条），结果见 `设计与验收.md`。

| 测试类 | 条数 | 覆盖内容 | 对应验收情境 |
|---|---|---|---|
| `BorrowPolicyTest` | 6 | 学生 14 / 教师 30、按类型路由、缺策略与重复注册报错 | B01、L01、L02 |
| `BookStateTest` | 15 | 四状态迁移与拒绝路径：可借/已借出/维修中/已遗失，含"维修中拒绝借阅与归还""结束维修回到可借""快照不随原书变化" | B02、B04、B05 |
| `LibraryBorrowReturnTest` | 13 | L01 学生借、L02 教师借、L03 再借已借出、L04 借维修中（状态/记录/事件/通知/审计全不变）、L05 归还与再借；另含未登记读者、代还、未借出归还、维修中归还、挂失、逾期、可借列表等补充项 | B01—B05、L01—L05 |
| `LibraryEventPublishTest` | 6 | 每监听器各 1 次、失败不发、异常隔离、退订、提交后送达、事件为快照 | B06 |
| `LibraryContainerWiringTest` | 4 | 容器装配业务、单例复用、经容器的监听器订阅、失败不改状态、重复实现报歧义 | T18（C 侧） |

失败项：无。T16（通知/审计）已由 D 按 5.1 的契约实现：`NoticeListener` 只处理借阅事件、正文取事件快照、不查仓储，`AuditListener` 只追加审计行；`LibraryNoticeListenerTest` 5 条覆盖"成功各一次、失败不触发、归还只进审计、换短信渠道流程不动、按 type 分流"，`LibrarySmsContainerWiringTest` 3 条再从容器里验证一遍。T18 的 C 侧由上面的 `LibraryContainerWiringTest` 证明，D 的 `LibraryApplication` 演示已把 A 容器 + C 业务 + 短信适配串起来并跑通。

### 6.1 报告用图清单

| 图 | 文件（`docs/figures/`） | 建议插入位置 | 说明 |
|---|---|---|---|
| 图 1 图书状态迁移图 | `fig1-book-state.png`（2600×1560） | "计算模型 / 状态迁移" 之后 | 四个状态、五条合法迁移，并单列 L04 的"维修中拒绝借阅" |
| 图 2 借阅执行时序图 | `fig2-borrow-sequence.png`（2880×1800） | "业务模式说明 / 模板方法" 附近 | 七个参与者、八个步骤、失败路径 |
| 图 3 业务类关系图 | `fig3-business-classes.png`（3000×2000） | "领域模型" 之后 | 七个包、依赖方向、`domain` 与 `state` 的已知耦合 |

三张图均为 2 倍像素（300 dpi 打印足够），`.svg` 同目录保留，需要改字号或配色时改 SVG 再用浏览器重新导出即可。
若要插入 DOCX，直接插 PNG 即可，不必转格式。

## 七、已知限制

- 仓储为内存实现，无持久化、无并发控制，按单线程演示场景设计。
- 事件同步发布，监听器处理时间计入业务调用耗时；监听器失败只记录日志。
- 未实现续借、预约、罚款计算与"每人最大借阅数"等扩展规则。
- "一本书同时最多一条借出中记录"由状态校验保证，仓储层未加唯一约束。
- 挂失（`LOST`）是任务书未要求的扩展状态，按组长意见保留；验收与报告以 B02 的三态
  （`AVAILABLE` / `BORROWED` / `MAINTENANCE`）为准，挂失相关测试一律标"补充"，不占用 L 编号。
- 命名映射：任务书的 `BorrowSucceededEvent`、`BorrowRecord` 在本项目中分别叫 `BookBorrowedEvent`、`LoanRecord`，语义与字段一致；为不牵动 D 的监听器与已合并代码，保留现名，验收时按此映射对照。
- 业务测试的手动装配版本与容器装配版本并存（前者用于快速定位业务问题，后者证明可被容器创建），刻意没有合并成一套，避免业务测试必须依赖容器才能跑。

## 八、骨架问题与修复记录

共享 `pom.xml` 与 `minispring-tests/pom.xml` 中 JUnit 依赖原写作 `org.junit:junit-jupiter:5.11.4`，
该坐标不存在（JUnit 5 聚合构件属于 `org.junit.jupiter`），导致测试依赖无法解析、`mvn test` 在编译前失败。
本分支已改为 `org.junit.jupiter:junit-jupiter`，`minispring-core` 与 `demo-venue` 未受影响。

## 九、AI 使用与人工核对

- AI 参与：按分工与验收提纲生成业务骨架、测试用例初稿、本说明初稿。
- 人工核对：逐类核对规则与 `docs/设计与验收.md` 的"关键约定"是否一致；核对四条模式位置与分工表一致；
  实际运行 `mvn clean verify` 并核对本人 44 条（业务 40 + T18 接线 4）结果、核对全员合并后 95 条全绿；
  对本人的类逐条准备"正常路径、异常路径、对应测试"的答辩说明。

## 十、个人总结（初稿，待本人修改并按手写签名确认）

我负责图书借阅这条业务线：借阅与归还流程、学生教师两种借期策略、图书状态机（任务书三态 + 保留的挂失终态）、模板方法骨架，
以及借阅记录与成功事件的发布。动手前先和 D 对了请求、事件、通知三处接口，确定了"事件只带快照、
监听器自己分流"的约定，后面他写通知与审计时不用再回来改我的类。

实现上有两点体会。一是把"失败不改状态、不写记录、不发事件"交给模板方法的固定顺序去保证，
比在每个方法里各写一遍判断可靠得多，测试也只需断言"记录数、事件数、状态"三件事。
二是状态对象只负责"允许就返回下一状态、不允许就抛异常"，`Book` 里一行 `if` 都没有，
后来加挂失这个终态时只新增一个 `LostState`，原有代码没动。

遇到的坑也记一下：骨架 `pom.xml` 里 JUnit 依赖的 groupId 写成了 `org.junit`，导致任何人跑测试都在
编译前失败，改回 `org.junit.jupiter` 后才恢复；另外 `LoanRecord` 一开始设计成可变对象，归还时改字段，
后来改成不可变、用 `returned(date)` 生成新版本，历史记录才留得住。

还没做完的是配合部分：T16 的通知/审计要等 D 落地监听器，T18 要等 A/B 的容器能注入 `LibraryService`。
这两处我都把契约和示例写进了文档，联调时按文档对一遍即可。

（本段为初稿，请本人按实际情况改写后再签字。）

