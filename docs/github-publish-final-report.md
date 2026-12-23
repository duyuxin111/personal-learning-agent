# GitHub 最终发布报告（当前状态）

## 许可证和生产依赖

[生产模块清单](../licenses/production-modules.csv)有 1,975 行及全部 444 个发布资产的 SHA-256。[最终许可证摘要](../licenses/production-license-summary.md)记录了重建结果、正向模块证据、不能逐字节对应的资源和 71 项结果。原 NOTICE、ChatUI MIT、字体 OFL 和原第三方许可证保留。已补充 Next polyfill 中 core-js 与 whatwg-fetch 的原声明。

## 发布文件安全检查

迁移历史基线有 2 个可达提交和 771 个不同 blob。检查每个 blob 和可识别 ZIP 内的 46 个条目，并单独检查了 SQL、环境配置与排除文件名。扫描常见密钥形态、私钥与证书头、本机路径及已配置凭据的精确匹配，未发现真实凭据。结论限上述规则，未把样例环境文件误当作明文密钥。许可证提交后再次扫描全部可达历史，实际结果随本轮交付确认。README 已明确上游和个人开发范围。

## Git / GitHub

| 项 | 状态 |
|---|---|
| 本地分支 | main |
| 初始提交 | d9e533261ab8ab911ff80f1a7b2b5ed9f5f0d720 |
| 许可证审计提交 | b454dccd86091ed1ae731383023f2524a419fd53 |
| 生产许可证提交 | 当前报告所在提交，使用 git log 查看其 SHA |
| 目标地址 | https://github.com/duyuxin111/personal-learning-agent |
| 认证 | 本机没有 gh，Git Credential Manager 未列出已登录 GitHub 账号。待用户浏览器授权后验证账号。 |
| 仓库创建、公开状态和远程内容 | 未创建，未确认目标的私有或已有提交状态 |
| origin 与推送 | 未配置，未推送 |
| 线上核验 | 未执行，尚无已确认的远端提交 |

当前**未正式公开发布**。认证为阻塞项；恢复操作时先核验活跃账号为 duyuxin111，检查目标仓库是否已有提交，再创建或配置远端。完整构建复现差异、Radix 和滚动条历史出处 caveat 见许可证摘要。RAG 只完成文档加载和切分，Embedding、VectorStore 和 Retriever 尚未接入。未修改原始上游仓库或完整备份。
