# MiniSpring 小组项目

当前状态（2026-12-09，本分支 `feature/venue-notice-d`）：

| 部分 | 负责人 | 状态 |
|---|---|---|
| Maven 多模块骨架、公共 API、四个注解 | 共同 | 已完成 |
| 容器：注册、查找、构造器 DI、作用域、生命周期 | A | 已实现，已合并进本分支，框架测试 9 条通过 |
| JDK 代理、`@Monitored`、日志/计时拦截器链、统计装饰器 | B | 2026-12-11：独立代理与日志/计时责任链已实现，5 项测试通过；容器自动接入、统计装饰器待完成 |
| 图书借阅业务、策略/状态/模板方法/事件发布 | C | 已合并，业务测试 30 条通过 |
| 场地登记、通知/审计监听器、短信适配器 | D | 已实现，20 条测试通过（含容器装配） |
| 两个业务演示入口 | D | 已实现并实际运行通过 |
| `mvn clean verify` 全量验收 | 全员 | 63 条通过；等 B 的 AOP 合并后需再复核 T09—T13 |

容器已可用，因此"容器创建对象 + 构造器注入 + `@Qualifier`"这一层是真实跑通的；
目前 B 的代理与拦截器链已能独立运行，尚未接入容器，所以 V02 的"代理增强正确"、T14 的拦截器轨迹、T18 的"AOP 仍生效"
三处断言如实标注为待执行，没有写成通过。

## B 的独立 AOP 演示（2026-12-11）

`ProxyFactory.create` 通过接口生成 JDK 动态代理，识别实现方法上的 `@Monitored`。调用时先记录开始日志，再执行计时拦截器和目标方法，最后记录成功或失败及结束日志。异常路径也计时，原异常传回调用方。每次调用新建责任链状态。

本次环境为 JDK 25、Maven 3.9.10，按 `--release 21` 编译。`AopProxyTest` 的 5 项测试通过，0 失败，0 错误：验证正常返回与执行顺序、未标注方法不增强、原异常传播与 finally、重复调用、代理对象身份。独立演示已实际运行。本次未重跑全量验收，尚未实现容器自动代理及 Bean 获取统计装饰器。

项目根目录下执行（当前环境已将现有依赖缓存复制到 `target/maven-repository`）：

```powershell
mvn -o "-Dmaven.repo.local=target/maven-repository" -pl minispring-tests -am test "-Dtest=AopProxyTest" "-Dsurefire.failIfNoSpecifiedTests=false"
java -cp "minispring-core/target/classes;minispring-tests/target/test-classes" edu.course.tests.framework.AopProxyTest
```

`target` 是临时构建目录，不提交或打包；执行 `clean` 也会清除其中的依赖缓存。正常 Maven 环境可直接用原有本地仓库，省略 `-o` 和 `-Dmaven.repo.local`。

## 目录与依赖

```text
minispring-project/
├─ pom.xml                 父工程：JDK 21、JUnit 5
├─ minispring-core/        注解与公共 API（A：容器；B：AOP 与统计）
├─ demo-venue/             场地登记（D）
├─ demo-library/           借阅核心（C）；通知、审计、短信适配（D）
├─ minispring-tests/       各成员编写自己的单元与集成测试
└─ docs/
   ├─ 分工.md              责任、顺序、贡献与签名
   ├─ 设计与验收.md        设计约定、模式位置、报告与验收清单
   ├─ C-图书业务设计.md      C 的业务设计与测试说明
   └─ D-场地与通知适配设计.md  D 的业务设计、观察者/适配器说明与装配方案
```

两个 demo 仅依赖 core；core 不得依赖业务或 Spring/Guice；测试模块以 test scope 依赖三个生产模块。
通知接口在两个业务中各自定义，避免业务相互依赖，也不把业务接口放入 core。

## 构建与测试

环境：JDK 21、Maven 3.9+，首次构建需要下载 Maven 插件和 JUnit。

```powershell
java -version
mvn -version
mvn clean test        # 编译并运行全部测试
mvn clean verify      # 完整验收（当前全部通过；集成测试补齐后再复核）
```

本机实测（JDK 21.0.2、Maven 3.9.16、Windows）：

```text
Tests run: 63, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

构成：C 的图书业务 30 条、A 的容器 9 条、C 的 T18 接线 4 条、D 的场地/通知/适配/装配 20 条。
测试类使用 `*Test`、`*Tests` 或 `*IT` 命名，统一由 Surefire 执行；测试模块配置了 `failIfNoTests=true`，
无测试时构建会失败，避免把空骨架误认为验收通过。

## 运行两个业务演示

先构建，再按 classpath 直接跑（Windows 用 `;` 分隔，Linux/macOS 用 `:`）：

```powershell
mvn -B clean package -DskipTests

java -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.venue.app.VenueApplication
java -cp "demo-library/target/classes;minispring-core/target/classes" edu.course.library.app.LibraryApplication
```

场地演示的实际输出（V01）：

```text
回执：场地已登记:A-801:教学楼201
登记总数：1
内存记录：[A-801:教学楼201]
邮件通知次数：1，收件人：小林，内容：场地已登记:A-801:教学楼201
校内公告次数：0（应为 0，说明 Qualifier 选中了邮件渠道）
```

图书演示的实际输出（L01、L03、L05、L07）：

```text
== L01 学生借阅 ==
借出日期：2026-12-09，应还：2026-12-23，状态：BORROWED
== L03 再借已借出的书 ==
被拒绝：BookStateException - 图书[B001]当前状态为已借出，不能借阅
== L05 归还 ==
归还日期：2026-12-09，状态：AVAILABLE
== L07 教师借另一本，走短信渠道 ==
应还：2027-01-08
短信网关调用次数：2
短信内容：借阅成功:B002:操作系统:应还2027-01-08
审计行数：3
```

演示用固定日期 `2026-12-09`，应还日期因此可预测（学生 14 天、教师 30 天），不随运行日期变化。
若终端中文显示异常，多半是控制台代码页问题（`chcp 936`），不影响断言结果。

## 场景演示与测试对应

- 场地登记（V01）：`VenueRegistrationTest` 断言回执 `场地已登记:A-801:教学楼201`、记录内容、通知接收者与内容、登记总数。
- 场地容器装配（T14）：`VenueContainerWiringTest` 断言 Qualifier 选中邮件渠道、singleton 同一实例、注入生效。
- 借阅通知与审计（T16）：`LibraryNoticeListenerTest` 断言借阅成功后通知与审计各一次，失败不触发。
- 短信适配（T17）：`SmsNoticeAdapterTest` 断言 `pushText` 调用一次、`false` 转为 `NotificationFailedException`。
- 图书容器装配 + 短信（T18）：`LibrarySmsContainerWiringTest` 断言网关调用一次、失败不触发、组件单例。
- 待 B：V02 的"代理增强正确"、T14 的拦截器轨迹、T18 的"AOP 仍生效"。

## 已知限制

- 不做前端、数据库、登录、HTTP API、真实邮件与短信，全部数据在内存中，单线程演示。
- 未实现 `@Component` 自动扫描与命令模式（进阶选做）。
- `@Monitored` 目前不产生代理（B 的 AOP 未提交），`getBeanAccessStats()` 恒为 `(0,0,0)`；
  这两项目前不能作为通过项写入报告。

## 协作规则

先看 [分工](docs/分工.md)，再看 [设计与验收](docs/设计与验收.md)。
每人同时提交实现、相应测试和说明；改动公共接口先与协作成员对齐。
不做前端、数据库、真实短信/邮件；优先完成必做功能。
成功打印不代替断言，构建成功也不代表所有测试都执行过；未实现或未通过的项要如实记录。
