# 独立迁移最终验收

## 迁移范围

从 module、根 Wrapper 和上游 LICENSE 提取 **495 个文件**。其中包括应用及测试源码、测试资源、四份 SQL、POM 和 **444 个** ChatUI 静态文件。独立项目在生成本报告前有 **502 个文件**，包含新增配置模板、忽略规则、两份技术文档、新 README、专用测试配置和数据库回归测试。本报告为第 **503 个**文件。

排除整个上游 Git 历史和其他业务模块、源码目录以外的 ignored 文件、旧 target、日志、IDE 文件、node_modules、前端可编辑源码、Admin 示例凭据及证书。验证产物写在临时目录，项目中不保留构建缓存或含运行属性的原始报告。保留上游 LICENSE 和源码许可头。没有初始化独立 Git 仓库。

## Maven 与配置

| 范围 | 验证结果 |
|---|---|
| Wrapper / JDK | Maven Wrapper 3.9.6，Java 17.0.20.1，编译 release 17 |
| 父级 | spring-boot-starter-parent 3.5.7，relativePath 为空 |
| BOM | Spring AI 1.1.2，Spring AI Alibaba 1.1.2.2，Alibaba Extensions 1.1.2.2 |
| 运行时 | OpenAI Model Starter、发布版 Agent Framework 和 Studio、传递 Graph Core、MyBatis-Plus 3.5.12、MySQL Connector/J、可选 GraalVM Python |
| 测试 | JUnit、Mockito、H2、Surefire 和 Failsafe，mysql-it 与 real-agent-evaluation 分别启用 |
| 资源 | MySQL schema、配置及静态 ChatUI 随 JAR 打包，可编辑前端仍位于上游 |
| 凭据 | DeepSeek Key 与 MySQL URL、用户名、密码均由环境变量提供。模块没有 Redis 服务配置 |

复制前按路径白名单与文本规则检查私钥头、常见 API Key 格式和个人绝对路径。最终配置已检查为环境变量引用，测试使用临时账号，不保留输入密钥、日志或报告中的本机路径。规则扫描不等于对所有格式的秘密审计。

## 修复记录

- 新增任务遇到并发唯一键冲突时，回查使用 MySQL 当前读，避免在同一事务读取到旧快照。并发数据库实测只留下一个任务，两次调用获得同一 ID。
- 完成任务使用带旧状态条件的原子更新，避免两个并发调用都成功。零行更新后用当前状态区分已完成与不存在。
- MySQL 测试须显式启用 profile，要求独立本地 schema 和专用账号，不再回退到应用数据源。测试使用无效占位模型密钥，测试流程没有访问模型。
- 选用框架的 BaseCheckpointSaver 接口装配 Agent。生产仍使用 MysqlSaver。真实模型评测的 H2 profile 注入 MemorySaver，绕开已知的 MySQL JSON 函数不兼容。真实模型入口本次仅编译，实际模型行为仍需证实。
- 修正评测成功分子只统计预期完成且实际完成的案例。首次离线回归发现 Mockito 事务服务 fixture 缺少 MyBatis-Plus lambda 映射初始化，已修正 fixture 并完整重跑。

## 最终验证（实际运行）

| 项目 | 结果 |
|---|---|
| Java 17 编译 | 通过 |
| 离线单测 | 68 项，**67 通过、1 跳过、0 失败、0 错误** |
| 隔离 MySQL 8.0.46 | **6 通过、0 跳过、0 失败、0 错误** |
| 打包 | mysql-it verify 成功并生成可执行 Boot JAR |
| ChatUI | 本地启动可执行 JAR。ChatUI HTML、12 个引用脚本均成功读取，Studio /list-apps 暴露 research_agent |
| 真实模型评测 | 未运行。没有调用 DeepSeek 或生成模型指标 |

MySQL 使用新临时数据目录、独立端口、新建 schema 和最小 DML 权限账号。在此实例验证任务持久化、会话元数据、并发重复新增、并发完成、回滚后重试以及新建 saver 读取已保存 checkpoint。临时服务已停止。回归保留了 Windows 无法创建符号链接时的显式跳过。未用浏览器执行完整交互或通过 SSE 请求生成模型回答。

| 测试类 | 运行阶段 | 用例 | 失败 | 错误 | 跳过 |
|---|---|---:|---:|---:|---:|
| AgentRunScopeAdviceTests | surefire | 3 | 0 | 0 | 0 |
| AgentEvaluationTests | surefire | 2 | 0 | 0 | 0 |
| KnowledgeDocumentLoaderTests | surefire | 22 | 0 | 0 | 1 |
| KnowledgeDocumentSplitterTests | surefire | 10 | 0 | 0 | 0 |
| LearningTaskServiceTests | surefire | 8 | 0 | 0 | 0 |
| LearningTaskToolTests | surefire | 3 | 0 | 0 | 0 |
| MysqlSaverConfigurationTests | surefire | 3 | 0 | 0 | 0 |
| PersistentThreadServiceTests | surefire | 7 | 0 | 0 | 0 |
| SafeTaskToolCallbackTests | surefire | 2 | 0 | 0 | 0 |
| StudioThreadHistoryAdviceTests | surefire | 3 | 0 | 0 | 0 |
| TaskToolResultTests | surefire | 3 | 0 | 0 | 0 |
| ThreadServiceInjectionTests | surefire | 2 | 0 | 0 | 0 |
| LearningTaskDatabaseIT | failsafe | 1 | 0 | 0 | 0 |
| PersistentThreadServiceDatabaseIT | failsafe | 1 | 0 | 0 | 0 |
| ReliabilityDatabaseIT | failsafe | 4 | 0 | 0 | 0 |

## 发布判断

**达到独立项目交付评审条件，可准备 GitHub 发布。**正式公开前确认仓库名称和许可证归属，并再次扫描待发布文件。个人演示版如实标注真实 DeepSeek 评测、浏览器交互验证、Embedding/向量检索未完成。会话作用域仍是本地单用户边界，当前不作为公开多用户服务部署。

配置应用 MySQL 与 DeepSeek 的四个环境变量及 schema 后，在项目根目录执行：

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

ChatUI 使用 http://127.0.0.1:8080/chatui/index.html?agent=research_agent 。
