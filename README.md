# MiniSpring 小组项目

当前状态（2026-12-13，`main`，A/B/C/D 四人的实现已全部合入）：

| 部分 | 负责人 | 状态 |
|---|---|---|
| Maven 多模块骨架、公共 API、四个注解 | 共同 | 已完成 |
| 容器：注册、查找、构造器 DI、作用域、生命周期 | A | 容器测试 9 条及 DefaultBeanFactoryTest 1 条通过 |
| JDK 代理、`@Monitored`、日志/计时拦截器链、统计装饰器 | B | 专项 19 条通过；新增完整轨迹、原运行时异常及默认工厂统计集成证据 |
| 图书借阅业务、策略/状态/模板方法/事件发布 | C | 含 MAINTENANCE 维修状态，业务测试 40 条通过 |
| 场地登记、通知/审计监听器、短信适配器 | D | 已实现，22 条测试通过（含场地/短信容器装配与维修场景集成验证） |
| 两个业务演示入口 | D | 已实现并实际运行通过 |
| 全量 Maven 验证 | 全员 | JDK 21 下 clean verify：95 条通过，0 失败、0 错误、0 跳过 |

容器已接入代理和统计：初始化原对象后包装代理、缓存最终对外对象，销毁仍作用于原对象。
场地 V02/T14 与图书短信 T18 已补齐代理及日志/计时断言，两个业务演示均实际运行通过。
维修场景已在容器层验证：借维修中图书走完整链路也不新增记录、事件、通知与审计，维修结束后可正常借出。

## B 的 AOP 与统计（2026-12-13）

`ProxyFactory.create` 通过接口生成 JDK 动态代理，识别实现方法上的 `@Monitored`。每次正常监控调用输出 LOG start、TIME start、TIME elapsedNs、LOG success、LOG end 五条日志。异常时 success 变为 failed，原异常传回调用方。每次调用新建责任链状态。

容器使用 `ProxyFactory.wrapIfNeeded` 自动包装监控对象。增强对象必须通过接口获取或注入；图书服务新增 `LibraryOperations`，场地沿用 `VenueOperations`。普通对象不代理，仍可按具体类获取。

请求路径为 `MiniApplicationContext → MetricsBeanFactory → DefaultBeanFactory → Context.lookup`。默认工厂沿用 A 的原始 lookup 委托；统计只包住外部 `getBean` 请求，内部依赖解析绕过装饰器。`getBeanAccessStats()` 返回总数、成功数、失败数快照，读取快照及业务方法调用不计数。

B 完成时使用 JDK 21.0.12.1、Maven 3.9.10 执行 clean verify：93 项通过；D 补齐维修场景集成验证后复跑为全量 95 项通过。B 专项共 19 项：`AopProxyTest` 7 项、`ContextAopMetricsTest` 11 项、`MetricsBeanFactoryTest` 1 项。设计、正常/异常时序图和 T09—T13 精确映射见 [B 的设计说明](docs/B-AOP与统计设计.md)。

项目根目录下执行（先把 `JAVA_HOME` 指向本机的 JDK 21，路径按自己的安装位置改；离线命令需要依赖已缓存）：

```powershell
# 把 D:\JDK 换成自己的 JDK 21 安装目录（Windows 用反斜杠或正斜杠均可）
$env:JAVA_HOME = 'D:\JDK'
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
mvn -version
mvn -o "-Dmaven.repo.local=$env:USERPROFILE/.m2/repository" clean verify
java -cp "minispring-core/target/classes;minispring-tests/target/test-classes" edu.course.tests.framework.AopProxyTest
```

本次仓库位于用户目录下，不会被项目 clean 删除。正常 Maven 环境可直接用默认仓库，省略 `-o` 和 `-Dmaven.repo.local`。`target` 不提交或打包。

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
mvn clean verify      # 完整验收
```

本次实测（JDK 21、Maven 3.9+、Windows；使用上方离线命令执行 clean verify）：

```text
Tests run: 95, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

构成：C 的图书业务 40 条、A 的容器与默认工厂 10 条、C 的 T18 接线 4 条、D 的场地/通知/适配/装配/维修集成 22 条、B 的 AOP 与统计 19 条。JDK 21 下编译、测试均实际执行，两个业务 main 也已重新运行成功。
测试类使用 `*Test`、`*Tests` 或 `*IT` 命名，统一由 Surefire 执行；测试模块配置了 `failIfNoTests=true`，
无测试时构建会失败，避免把空骨架误认为验收通过。

## 运行两个业务演示

先构建，再按 classpath 直接跑（Windows 用 `;` 分隔，Linux/macOS 用 `:`）：

```powershell
mvn -B clean package -DskipTests

java -cp "demo-venue/target/classes;minispring-core/target/classes" edu.course.venue.app.VenueApplication
java -cp "demo-library/target/classes;minispring-core/target/classes" edu.course.library.app.LibraryApplication
```

场地演示的业务输出（V01，省略新增的日志/计时行）：

```text
回执：场地已登记:A-801:教学楼201
登记总数：1
内存记录：[A-801:教学楼201]
邮件通知次数：1，收件人：小林，内容：场地已登记:A-801:教学楼201
校内公告次数：0（应为 0，说明 Qualifier 选中了邮件渠道）
```

图书演示的业务输出（L01、L03、L05、L07，省略新增的日志/计时行）：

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
- 维修场景集成（T18-D / L04）：`LibraryMaintenanceContainerWiringTest` 断言借维修中图书时状态、记录、事件、通知、审计都不新增，失败路径的日志/计时仍完整；结束维修后可正常借出。
- B：V02/T14 的代理身份与日志/计时顺序、T18 图书短信业务成功/失败时的增强均已补齐断言并通过。

## 已知限制

- 不做前端、数据库、登录、HTTP API、真实邮件与短信，全部数据在内存中，单线程演示。
- 未实现 `@Component` 自动扫描与命令模式（进阶选做）。
- JDK 代理仅支持接口调用；带 `@Monitored` 的 public 实例方法必须在接口中声明。增强对象按具体类获取或注入会明确报错。
- Bean 获取统计不统计业务方法调用次数；容器内部依赖解析不计数。

## 协作规则

先看 [分工](docs/分工.md)，再看 [设计与验收](docs/设计与验收.md)。
每人同时提交实现、相应测试和说明；改动公共接口先与协作成员对齐。
不做前端、数据库、真实短信/邮件；优先完成必做功能。
成功打印不代替断言，构建成功也不代表所有测试都执行过；未实现或未通过的项要如实记录。
