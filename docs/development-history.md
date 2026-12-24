# 开发历史

- **V1.0** · 上游 chatbot 示例扩展。加入 DeepSeek 学习助手、任务工具、MySQL 任务存储、持久会话、图 checkpoint 和 ChatUI 历史回显。迁移起点为原工作区 HEAD `9eba7e7` 加当时已核对的未提交改动。
- **V2.1** · 增加结构化工具结果、参数校验、默认收紧工具权限、会话运行范围及幂等标识。补齐固定案例与真实评测入口。旧真实评测在模型调用前被 H2 与 MysqlSaver SQL 不兼容阻断。
- **V2.2 初期** · 完成受控 Markdown 读取和 token 切分。Embedding、向量数据库、检索及 Agent 集成为后续工作。
- **独立迁移** · 保留框架依赖版本，整理环境变量与 Wrapper，明确真实评测和数据库测试的启动边界，并补充独立数据库的并行与 checkpoint 验证。


- **工程质量回归** · 加严工具 JSON 契约，校验 Agent 写入的操作标识，将数据库可重试提示限定在暂态查询异常，并统一会话别名与实际 checkpoint 键。新增真实 MySQL 回调重放用例。实际验收见 [工程验收与简历证据](engineering-validation.md)。
