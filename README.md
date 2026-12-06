# MiniSpring 小组项目

当前状态（2026-12-06）：

| 部分 | 负责人 | 状态 |
|---|---|---|
| Maven 多模块骨架、公共 API、四个注解 | 共同 | 已完成 |
| 容器：注册、查找、构造器 DI、作用域、生命周期 | A | 实现位于 `feature/container-a` 分支，尚未合并到 `main` |
| JDK 代理、`@Monitored`、日志/计时拦截器链、统计装饰器 | B | 未提交 |
| 图书借阅业务、策略/状态/模板方法/事件发布 | C | 已合并，业务测试通过 |
| 场地登记、通知/审计监听器、短信适配器 | D | 已实现，业务测试通过；容器装配待 A/B |
| T14、T18 集成测试，`mvn clean verify` 完整验收 | 全员 | 待容器与 AOP 合并后执行 |

因此本仓库现在可以编译并运行**业务单元测试**，但还不能运行"容器创建对象 + 代理增强"的集成测试，
也没有可运行的 `main` 演示入口（`MiniApplicationContext` 尚未合并）。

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
Tests run: 43, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

其中 C 的图书业务测试 30 条，D 的场地/通知/适配测试 13 条。
测试类使用 `*Test`、`*Tests` 或 `*IT` 命名，统一由 Surefire 执行；测试模块配置了 `failIfNoTests=true`，
无测试时构建会失败，避免把空骨架误认为验收通过。

## 场景演示

- 场地登记（V01）：`VenueRegistrationTest` 断言回执 `场地已登记:A-801:教学楼201`、记录内容、通知接收者与内容、登记总数。
- 借阅通知与审计（T16）：`LibraryNoticeListenerTest` 断言借阅成功后通知与审计各一次，失败不触发。
- 短信适配（T17）：`SmsNoticeAdapterTest` 断言 `pushText` 调用一次、`false` 转为 `NotificationFailedException`。
- 容器装配版本（V02、T14、T18）：待 A 的容器与 B 的 AOP 合并后补充。

## 已知限制

- 不做前端、数据库、登录、HTTP API、真实邮件与短信，全部数据在内存中，单线程演示。
- 未实现 `@Component` 自动扫描与命令模式（进阶选做）。
- 容器与 AOP 未合并前，`mvn clean verify` 只覆盖业务单元测试，不能作为最终验收结论。

## 协作规则

先看 [分工](docs/分工.md)，再看 [设计与验收](docs/设计与验收.md)。
每人同时提交实现、相应测试和说明；改动公共接口先与协作成员对齐。
不做前端、数据库、真实短信/邮件；优先完成必做功能。
成功打印不代替断言，构建成功也不代表所有测试都执行过；未实现或未通过的项要如实记录。
