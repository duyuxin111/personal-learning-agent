# GitHub 最终发布报告（当前状态）

## 许可证和生产依赖

[生产模块清单](../licenses/production-modules.csv)有 1,975 行及全部 444 个发布资产的 SHA-256。[最终许可证摘要](../licenses/production-license-summary.md)记录了重建结果、正向模块证据、不能逐字节对应的资源和 71 项结果。原 NOTICE、ChatUI MIT、字体 OFL 和原第三方许可证保留。已补充 Next polyfill 中 core-js 与 whatwg-fetch 的原声明。

## 发布文件安全检查

迁移历史基线有 2 个可达提交和 771 个不同 blob。检查每个 blob 和可识别 ZIP 内的 46 个条目，并单独检查了 SQL、环境配置与排除文件名。扫描常见密钥形态、私钥与证书头、本机路径及已配置凭据的精确匹配，未发现真实凭据。结论限上述规则，未把样例环境文件误当作明文密钥。许可证提交后再次扫描全部可达历史，实际结果随本轮交付确认。README 已明确上游和个人开发范围。

## Git 与 GitHub 发布

| 项目 | 结果 |
|---|---|
| 公开仓库 | [duyuxin111/personal-learning-agent](https://github.com/duyuxin111/personal-learning-agent) |
| 可见性与默认分支 | Public，main |
| 初始提交 | d9e533261ab8ab911ff80f1a7b2b5ed9f5f0d720 |
| 第三方许可证专项审计 | b454dccd86091ed1ae731383023f2524a419fd53 |
| 首次公开推送的生产许可证提交 | e37f39ad29bcd54792139ade1bb8535a952c8a46 |
| 首次推送文件数 | 1098 个；GitHub 递归文件树的路径和 blob SHA 与本地提交完全一致 |
| 页面和关键内容 | 未认证网页请求返回 HTTP 200；GitHub README API 可读取 README.md；文件树存在 LICENSE、NOTICE、licenses 和 docs |
| origin 与推送 | HTTPS origin，main 已正式公开推送，无强制覆盖 |

本报告记录首次已验证的发布 SHA。本报告提交自身的 SHA 使用 git log 取得。

## 仍待完成

RAG 仅完成文档加载和切分，Embedding、VectorStore、Retriever 尚未接入。生产资产的保守映射和历史版本声明边界见 [许可证摘要](../licenses/production-license-summary.md)。历史敏感信息扫描未发现真实凭据。发布没有改动原始上游仓库、完整备份或原始 444 个 ChatUI 文件。
