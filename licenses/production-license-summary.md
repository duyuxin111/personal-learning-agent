# 生产前端许可证核验

## 重建与发布资产映射

在临时目录复制上游前端源码、锁文件及本地 pnpm 依赖，保持上游 checkout 和完整备份只读。第一次重建失败于 Windows 跨盘联接的模块解析；用临时物理依赖副本重建成功。保持 Next 15.3.2 的 STATIC_EXPORT 路径，只在临时配置添加 webpack stats 插件。没有开启生产 sourcemap，也未将重建结果替换进仓库。

| 证据 | 结果 |
|---|---|
| 逐文件 SHA-256 | 444 个发布资产全部列入 [production-modules.csv](production-modules.csv)。429 个文件与新导出逐字节相同，其中 360 个 JavaScript 文件。 |
| 变动 JavaScript | 对原 webpack 模块函数计算 SHA-256，以 module ID 和内容同时匹配重建 stats。仅五个生成的 Promise 导入入口没有对应的相同 ID；按实际函数体确认是 module-loader glue。另两个不同路径的脚本是 Next 按 build ID 命名的 manifest。 |
| 非 JS 差异 | 四个 HTML、三个 TXT 和一个 CSS 文件没有精确重建。HTML/TXT 是生成的页面及 route 数据。CSS 有 Tailwind 工具类及与重建相同的 Inter 字体资源引用，不将不同 CSS 的重建结果标为精确映射。 |
| 导出清单 | 1,975 行（资产可对应多个模块）。来源包含完整 byte match、相同模块函数、官方预构建输入和生成文件结构。此 CSV 不填造不存在的源码映射。 |

官方 Next 15.3.2 预构建 polyfill 与发布的 polyfills-42372ed130431b0a.js SHA-256 一致。其 [版本清单](https://github.com/vercel/next.js/blob/v15.3.2/packages/next-polyfill-nomodule/package.json)与[入口源码](https://github.com/vercel/next.js/blob/v15.3.2/packages/next-polyfill-nomodule/src/index.js)确认内嵌 core-js 3.38.1、object-assign 4.1.1、whatwg-fetch 3.0.0，均为 MIT。object-assign 原声明已在本仓库。此次新增 [core-js 3.38.1](supplement/core-js-3.38.1.txt) 和 [whatwg-fetch 3.0.0](supplement/whatwg-fetch-3.0.0.txt) 原版权及许可，来源为 [core-js tag](https://github.com/zloirock/core-js/blob/v3.38.1/LICENSE) 和 [whatwg-fetch 的 npm gitHead](https://github.com/github/fetch/blob/cc84bc284bd2d8eeddaf1c6a68e02e5329482f97/LICENSE)。

## 71 项复核

[对账表](production-candidate-reconciliation.csv)完整保留原判定和新证据。此前的 3 个成品组件持续确认，12 个客户端候选中的 11 个确认进入成品；其余 1 个 format 0.2.2 没有成品模块映射。11 个原先分发未确认项及 45 个构建或原生候选均未在新版对应的成品证据中定位。未将这种结果当成所有间接内嵌代码均不存在的证明。

- **Radix**：十个原待确认的 primitives 现在有实际出包模块与精确安装版本。九个查询成功的 npm 版本指向相同 gitHead fcef0668a5c827e5a4baac405474d75680f9a4eb，许可证文本逐份核对一致。其余 react-use-previous 1.1.1 的本地版本与 MIT 字段已确认，独立 npm gitHead 未取到。保留共享 MIT 文本。
- **victory-vendor 36.9.2**：npm 元数据为 MIT AND ISC，未证实成品直接分发该包。保留现有候选材料。它的元数据没有被用作其他实际分发的 D3 组件许可证。
- **react-remove-scroll-bar 2.3.8**：确认该版本出包，npm 同版本元数据为 MIT。完整官方仓库 MIT 权限与版权已保留，未取得该版本的独立许可证或历史 gitHead，仍保留版本对应 caveat。
- **format 0.2.2**：确切版本源文件与 README 明示 MIT，原版权已保留。未发现出包字节，不强制将它计为分发。
- **khroma 2.1.0**：npm license 字段未声明，但成品模块能定位，已核对 npm 包原许可证为 MIT，原版权文本已在 npm 目录。

## 保守发布口径

保留 Apache 2.0、NOTICE、上游 ChatUI MIT、原 npm 集合、110 份 Next 内嵌依赖声明、字体 OFL 和本轮补充声明。没有删除许可证或更改历史。完整逐字节复现尚有 CSS 与生成页面的差异，以及两个历史版本出处的限制。保守做法是保持全部现有归属及其原文本、公开本映射的置信边界，避免把缺失编译数据写成精确 BOM。若要求完全逐资产重现，应保留原始发布时的 webpack stats 和构建 ID，或采用可完整复现的下一版产物后再审查。现有 444 个静态资源不为达成该项而替换。
