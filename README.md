# Personal Learning Agent

基于 Java 17 和 Spring AI Alibaba 的个人学习助手。通过 DeepSeek 对话，使用工具管理学习任务，并在 MySQL 保存会话目录和 Agent checkpoint。

本项目基于 [Alibaba Spring AI Alibaba 的 chatbot 示例](https://github.com/alibaba/spring-ai-alibaba) 开发。个人开发范围包括学习任务工具、业务数据层、工具校验和幂等、会话持久化接入与历史回显、评测入口、Markdown 文档读取与切分，以及独立项目的配置和验证。ReactAgent 图执行、MysqlSaver 和 Studio ChatUI 来自上游框架。见 [LICENSE](LICENSE)、[NOTICE](NOTICE) 及 [第三方许可证](licenses/README.md)。

## 功能状态

| 状态 | 能力 |
|---|---|
| 已实现 | DeepSeek 接入、ReactAgent 与 SSE、任务新增/列表/完成、工具参数校验和错误结构、会话目录与历史、MySQL checkpoint |
| 已实现的 RAG 基础 | 受控 Markdown 读取、稳定文档 ID、token 切分、Unicode 边界修复和可追溯片段 |
| 开发中 | Agent Evaluation，含 26 条固定样例及真实执行入口；有效模型指标待采集 |
| 尚未实现 | Embedding、VectorStore、Retriever、RAG Prompt 和 Agent 检索集成 |

```mermaid
flowchart LR
    UI[Studio ChatUI] -->|SSE| A[ReactAgent]
    A <--> M[DeepSeek]
    A <--> T[ToolCallback]
    T --> S[LearningTaskService]
    S --> P[MyBatis-Plus]
    P --> DB[(MySQL)]
    A --> C[MysqlSaver]
    C --> DB
    UI --> H[PersistentThreadService]
    H --> DB
```

当前 RAG 仅完成文档加载和切分，可离线测试。

### 五层架构

| 层 | 当前实现 |
|---|---|
| 表现层 | Studio ChatUI 和 SSE 返回 |
| Agent 编排层 | ReactAgent 调度 DeepSeek、工具调用和上下文 |
| 工具接入层 | FunctionToolCallback 描述参数与委托函数，包装器校验 JSON，拦截器注入 operationId |
| 业务层 | LearningTaskService 定义任务规则与事务，PersistentThreadService 管理会话目录 |
| 数据层 | MyBatis-Plus 持久化任务和会话，MysqlSaver 保存 Agent 图状态 |

## 技术栈与运行链

Java 17、Spring Boot 3.5.7、Spring AI 1.1.2、Spring AI Alibaba 1.1.2.2、MyBatis-Plus 3.5.12、MySQL 8、DeepSeek。ChatUI 为上游 Studio 的静态 React 产物。

Studio 接收 `/run_sse` 请求，Agent 用 `threadId` 恢复相应上下文，再调用 DeepSeek。模型返回工具名和 JSON 参数时，Agent 调用已注册回调。工具验证参数后进入 `LearningTaskService`，由 MyBatis-Plus Mapper 操作 `learning_task`。工具结果作为下一次模型调用的观察，前端通过 SSE 接收回答。新增任务可按同一线程、同一轮次及标题去重，数据库唯一索引兜底。这个标识对重新发送并产生新轮次的请求并不等价于全局请求 ID。

`PersistentThreadService` 接管 Studio 会话目录，支持创建、查询和软删除。`MysqlSaver` 使用 `GRAPH_THREAD` 和 `GRAPH_CHECKPOINT`。历史展示来自 checkpoint 的消息，不依赖前端内存。更多见 [架构](docs/architecture.md) 和 [开发历史](docs/development-history.md)。

同一会话经 MySQL 匹配后以数据库中的原始线程 ID 运行，避免大小写别名产生不同的操作标识。Agent 新增工具缺少 operationId 时拒绝写入。参数 JSON 拒绝重复键、额外字段及尾随内容。仅明确属于暂态数据库异常的查询结果标记为可重试，应用不会自动重试写入。

## 环境与启动

1. 准备 Java 17、可访问 Maven 依赖的环境和 MySQL 8。Wrapper 固定 Maven 3.9.6。
2. 创建专用应用数据库及账号。依次应用 `src/main/resources/db` 下的 `learning-task-schema.sql`、`agent-thread-metadata-schema.sql`、`graph-checkpoint-schema.sql` 和 `V2_1__learning_task_operation_id.sql`。最后一份是一次性迁移，已有列和索引时先核对状态。Saver 启用 `CREATE_NONE`。
3. 设置 `DEEPSEEK_API_KEY`、`MYSQL_URL`、`MYSQL_USERNAME`、`MYSQL_PASSWORD`。参考 [.env.example](.env.example)。通过当前 shell、IDE 或部署系统注入，Maven 与 Spring Boot 默认不会自动读取 .env。
4. 在项目根目录运行以下 PowerShell 命令。模型密钥和数据库密码由本地安全配置注入。

```powershell
$env:MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/personal_learning_agent'
$env:MYSQL_USERNAME = '<应用账号>'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

访问 [ChatUI](http://127.0.0.1:8080/chatui/index.html?agent=research_agent)。本项目默认面向单用户演示。会话 ID 校验不提供身份认证，Shell、文件读取和 Python 作为可选工具默认不注册到 Agent。

## 本轮验证

- Java 17 编译通过。离线测试 73 通过、0 失败、0 错误、1 跳过。跳过项为 Windows 符号链接测试。
- 隔离 MySQL 8.0.46 集成测试 7 通过、0 失败、0 错误、0 跳过，包含并发新增/完成、事务回滚、工具回调重放和 checkpoint 持久化。
- 文档切分专项 10/10 通过。保留 26 条固定评测案例，本轮没有把整套案例作为真实模型基准运行。
- 真实 DeepSeek、JVM 重启和浏览器验证记录见 [工程验收与简历证据](docs/engineering-validation.md)。

## 测试

```powershell
.\mvnw.cmd -o compile
.\mvnw.cmd -o test
.\mvnw.cmd -o -Pmysql-it verify
```

初次安装依赖时可去掉 `-o`。常规单测不需要外部数据服务。MySQL profile 需要独立本地 MySQL，要求 URL 指向 `jdbc:mysql://127.0.0.1:<port>/pla_it_<12位小写十六进制>`，专用用户名为 `pla_it`。先初始化四份 SQL，再注入 `PLA_TEST_MYSQL_URL`、`PLA_TEST_MYSQL_USERNAME`、`PLA_TEST_MYSQL_PASSWORD`。真实模型评测使用 `-Preal-agent-evaluation verify`，必须明确启用且配置 DeepSeek 凭据。两个集成 profile 分开执行。

```text
src/main/java/       Agent、业务、会话和知识文档
src/main/resources/ 数据库脚本和内置 ChatUI
src/test/            离线测试、隔离 MySQL 测试和评测
docs/                架构、开发历史和迁移结果
.mvn/wrapper/        Maven Wrapper
```
