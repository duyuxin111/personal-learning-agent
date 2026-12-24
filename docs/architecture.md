# 架构

| 路径 | 主要组件与职责 |
|---|---|
| Agent 配置 | `ChatbotAgent` 通过 `openAiChatModel` 注入 DeepSeek 兼容客户端，构造 ReactAgent，由 `AgentStaticLoader` 注册为 `research_agent`。 |
| 发送消息 | Studio `ExecutionController` 接收 SSE 请求。项目 `AgentRunScopeAdvice` 查找有效会话，框架再执行模型节点和工具节点。 |
| 工具和业务 | `SafeTaskToolCallback → LearningTaskTool → LearningTaskService → LearningTaskMapper → MySQL`。框架将工具返回的 JSON 放回对话。业务错误和连接异常分别归类。 |
| 会话目录 | `PersistentThreadService` 以 `@Primary` 替换 Studio 默认 ThreadService，按 app、用户、线程和删除状态查询。 |
| Agent 状态 | `MysqlSaver` 保存图运行状态，下一轮以相同线程加载。HTTP 历史回显由 `StudioThreadHistoryAdvice` 适配。软删除会话目录不会清除 checkpoints。 |
| 知识文档 | `KnowledgeDocumentLoader` 保留 UTF-8 原文与来源，`KnowledgeDocumentSplitter` 产生有文档 ID、片段 ID 与序号的 chunk。该链路可独立测试。 |

任务表、会话目录、图状态是不同存储。任务 SQL 由事务 Service 管理，帧输出和 checkpoint 由框架管理，两者并不构成分布式事务。新增时唯一索引防重复插入。若插入遇并发冲突，业务使用 MySQL 当前读检查已提交的原任务。完成操作用 `completed=false` 作为更新前置条件，只有一个并发调用能推进状态。

内置 ChatUI 源于上游 Spring AI Alibaba Studio 静态产物。原始前端可编辑源码位于上游仓库 `spring-ai-alibaba-studio/agent-chat-ui`，这里不以其作为 Maven 构建输入。


## 工具和会话的边界

工具映射先用严格 JSON 解析，再调用单一业务回调。拒绝重复字段、调用对象后的尾部内容和未知参数。新增回调在 Agent ToolContext 中要求操作标识；拦截器从已恢复的线程及用户消息轮次建立标识。兼容的直接业务创建仍可走原有无操作标识接口。工具结果区分 INVALID_ARGUMENT、业务错误与 SYSTEM_ERROR。查询只对暂态数据访问错误提供可重试提示。

Studio 请求从 MySQL 找到会话后使用持久化的 canonical threadId。历史回显和 Agent 恢复继续使用同一 checkpoint 键空间。该边界面向单用户本地演示，默认绑定回环地址，可以显式配置 SERVER_ADDRESS。线程校验不提供身份认证，也没有为同线程重叠 SSE 调用提供跨进程串行语义。
