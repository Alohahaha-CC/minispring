# MiniSpring 小组项目

当前是开发骨架：已建立 Maven 模块、公共 API、四个注解和职责目录；容器、代理、业务及测试尚未实现。

## 目录与依赖

```text
minispring-project/
├─ pom.xml                 父工程：JDK 21、JUnit 5
├─ minispring-core/        A：容器；B：AOP 与统计
├─ demo-venue/             D：场地登记
├─ demo-library/           C：借阅核心；D：通知、审计、短信
├─ minispring-tests/       各成员编写自己的单元与集成测试
└─ docs/
   ├─ 分工.md              责任、顺序、贡献与签名
   └─ 设计与验收.md        设计约定、模式位置、报告与验收清单
```

两个 demo 仅依赖 core；core 不得依赖业务或 Spring/Guice；测试模块依赖三个生产模块。
通知接口暂在两个业务中各自定义，避免业务相互依赖，也不把业务接口放入 core。

## 开发与验证

环境：JDK 21、Maven，首次构建需要下载 Maven 插件和 JUnit。
在本目录运行：

```powershell
java -version
mvn -version
mvn clean compile
mvn clean verify
```

`compile` 用于检查骨架编译。当前没有测试，`verify` 应在测试模块明确失败；这不代表功能已完成。
测试类使用 `*Test`、`*Tests` 或 `*IT` 命名，统一由 Surefire 执行。
两业务的真实运行命令，在入口实现并验证后补充，当前无可运行演示。

骨架检查记录：五个 POM 的 XML 解析通过；本机 JDK 25 使用 `javac --release 21` 编译全部 Java 源文件通过。
Maven 验证尚未完成：本机默认仓库 `C:\.m2\repository` 无法创建，Maven 在编译前退出。
需配置可写的 Maven 本地仓库，并在 JDK 21 环境下完成正式验证。

## 协作规则

先看 [分工](docs/分工.md)，再看 [设计与验收](docs/设计与验收.md)。
每人同时提交实现、相应测试和说明；改动公共接口先与协作成员对齐。
不做前端、数据库、真实短信/邮件；优先完成必做功能，扫描和命令模式暂不实现。
