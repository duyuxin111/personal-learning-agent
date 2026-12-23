# 第三方许可证专项审计

**公开发布判断：暂缓。**本轮补齐了能核实的许可证和版权材料。当前生产包无 sourcemap 或逐 chunk 模块清单，部分编译依赖的最终分发归属及版本级声明仍需确认。

## 1. 核验范围

以 main 初始提交 d9e533261ab8ab911ff80f1a7b2b5ed9f5f0d720 为基线。逐个比对了 444 个 ChatUI 文件和本机上游 out 导出，字节一致。包含 367 JS、27 WOFF2、20 WOFF、20 TTF、4 HTML、3 TXT、2 CSS、1 SVG，无独立 WASM、Node 二进制或 JS sourcemap。

上游 .next 目录有 436 个同路径同字节文件。react-loadable-manifest.json 的 346 个不同 JS 路径、app-build-manifest.json 的 14 个、build-manifest.json 的 11 个均存在于发布目录。manifest 可定位载入资源。Next webpack trace 可以区分 server、edge-server 与 client 编译。经读取版本对应 package.json，有 **223 个客户端编译包版本条目**。[客户端编译清单](../licenses/client-compilation-inventory.csv)含各包的 npm 许可证字段。编译证据不能替代 tree-shaking 后的最终字节证据。

## 2. 可在发布产物定位的第三方构件

| 构件 | 许可 | 证据 |
|---|---|---|
| Studio ChatUI | MIT | 原始静态导出逐文件一致，保留 Brace Sproul 原 MIT 许可。 |
| Next.js 15.3.2 | MIT | main-6cacce84a92ac13c.js 版本标识、框架与 manifest。 |
| React / React DOM | MIT | framework-c2096c3f986b5c3e.js 中 19.1.0 标识和 React 运行时特征，与相关原声明对应。 |
| KaTeX JS/CSS | MIT | 5600 chunk 的 KaTeX 相关模块、CSS 与 npm 许可。JS 副本的版本边界需完整模块映射。 |
| KaTeX 字体 | OFL 1.1 | 60 个带 KaTeX 名称的字体文件。保留精确 TTF 的 Design Science、Khan Academy 版权及逐字体保留名称。 |
| Inter 字体 | OFL 1.1 | Next Font manifest、CSS 及其余 7 个 WOFF2。保留字体项目的完整 OFL 与版权。 |
| FastDom 1.0.12 | MIT | 2794.3bd67721558fa354.js 的 fastdom、measure/mutate，声明取自确切 npm 包的 README。 |
| react-remove-scroll-bar 2.3.8 | MIT | 5600-77e4f0263e01e0c8.js 的 data-scroll-locked 和特征 CSS。保留官方仓库 LICENSE。 |
| rehype-katex 7.0.1 | MIT | 5600 chunk 的 Could not render math with KaTeX 与模块实现对应，声明来自确切 npm gitHead。 |
| Mermaid parser | MIT | react-loadable manifest 把 @mermaid-js/parser 1.2.1 对应动态模块指向实际发布的 chunk。 |
| React Syntax Highlighter / refractor | MIT | 独立的 react-syntax-highlighter_languages_refractor_* 发布文件。单个语法源的归属按原声明保留。 |
| Maven Wrapper 3.2.0 | Apache-2.0 | 单独分发的 Wrapper JAR，保留内嵌 LICENSE 与 NOTICE。 |

Next 内嵌模块中，buffer、process、react、react-dom、react-server-dom-webpack 和 scheduler 出现在客户端 trace。现存六组内嵌许可均为 MIT，保留各组声明，不以 npm 外层许可覆盖。这不是完整成品 BOM。由 Maven 在用户机器上解析的 Java 库不是本次提交内的 ChatUI 字节。

## 3. 71 个候选的逐项处置

分发未确认 **11** 项、客户端编译，出包待确认 **12** 项、成品命中 **3** 项、构建或原生候选，未发现分发 **45** 项。[逐项结果](../licenses/release-candidates-71.csv)列出每个包版本、当前许可证证据、分发判断、判断证据、声明路径和来源。

- 三个成品命中已补声明。客户端编译类还补上了 Radix、remark-math、format 的声明，未把这些包全部认作成品命中。
- format 0.2.2 的 npm 元数据未声明许可证。确切版本的源码头和 README 均指向 Sami Samhuri 的 MIT 授权，[作者许可页面](https://sjs.mit-license.org/)可核对。补充文档同时保留包源码和 README 的原版权日期。
- FastDom 的完整许可位于确切版本 README。react-remove-scroll-bar 的许可来自[官方仓库](https://github.com/theKashey/react-remove-scroll-bar/blob/master/LICENSE)，2.3.8 的历史声明字节一致性尚未确认。Radix 的共同 MIT 文本固定到 primitive 1.1.2 的 npm gitHead，其他各子包历史版本同一性待核对。
- 平台专属 esbuild、SWC、Sharp libvips，以及少数构建辅助项没有对应 native 文件或独立 WASM 成品。该证据不能排除构建器注入的浏览器运行时。
- 分发未确认项包括 @cfworker/json-schema、js-tiktoken、langsmith、highlightjs-vue、strictdom、victory-vendor 等。npm SPDX 只作为声明线索，尤其 victory-vendor 的 MIT AND ISC 不能替代实际 vendored 子组件声明。未见其实际发出的模块，不把它列为已分发，也不直接认定可排除。

## 4. 必须保留与最小方案

| 授权 | 适用保留事项 |
|---|---|
| [MIT](https://opensource.org/license/mit) | 随复制件或实质部分保留原版权、许可及免责声明。 |
| [Apache-2.0 第 4 条](https://www.apache.org/licenses/LICENSE-2.0) | 提供完整许可证、保留适用声明和必要的上游 NOTICE；按条款说明修改。 |
| [BSD-2-Clause](https://opensource.org/license/bsd-2-clause) / [BSD-3-Clause](https://opensource.org/license/bsd-3-clause) | 保留版权、条件及免责声明，并按条款在二进制随附材料重现；三条款版本额外限制背书。 |
| [ISC](https://opensource.org/license/isc-license-txt) | 保留原版权与许可和免责文本。 |
| [OFL 1.1](https://openfontlicense.org/open-font-license-official-text/) | 伴随字体保存 OFL、实际版权与适用 Reserved Font Names。字体继续按 OFL 分发。 |

必须保留根 Apache 许可及 NOTICE、Studio ChatUI MIT、Next/React 及内嵌依赖原版权、相关 npm 作者声明、Inter 和 KaTeX 字体版权/保留名称、Wrapper 内嵌声明。已有 npm 目录 464 份文件只有 199 个不同 SHA-256；110 份 Next 声明只有 76 个不同 SHA-256。若按内容去重，需保持每个组件及版本到原声明的映射。别把 MIT 等同于任何一份 MIT 声明，也别在没有最终依赖图时删除疑似服务端或构建文件的原声明。

最小且充分的交付方式是：在独立前端构建中导出 Webpack production chunk/module 清单，将其与每个拟分发资产的 SHA-256 绑定。以该清单保留实际组件版本的版权、条款、NOTICE 和字体声明，按字节相同去重。明确验证仅构建的包之后再从分发集合中移除。本轮没有删除已有许可证。

## 5. 剩余问题、Git 与格式

公开推送前需补齐生产包精确模块归属和仍有疑问的逐版本许可。当前没有证据证明所有未知候选实际进入发布包，也不能证明它们都不在其中。

初始提交的作者与提交者均使用 GitHub users.noreply.github.com 邮箱格式，实际账号归属未核验。历史初始提交已有 90 条尾随空格、22 条末尾空行及 8 条缩进空格先于 Tab 的诊断；本次不改写历史。新改动单独通过 git diff --cached --check。原仓库、静态产物和已有许可证文本保持不变。
