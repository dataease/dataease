## 本轮需核对作者原话

回读 request，根据已确定的图表目录独立绑定所有明确要求。输出 authorRows。rowHints 有内容时，逐项保留其中的原文 quote、position、fullWidth、equalWidth，在每条中补充准确的 type 或 key。再补齐遗漏的明确要求。请核对每个引用的目标与 slots 一致。排名先后、展示条数和相邻的其他图表名称都不代表行位要求。

- 每条结果形如 `{"key":"组件目录中的 key","position":1,"quote":"作者写明行位和对象的连续原文"}`。图表用目录里的实际 key，整个查询栏用 "$query"。涉及某类型全部图表时用 type 代替 key，即使该类型只有一张图。如 `{"type":"indicator","position":1,"quote":"指标放在首行"}`。position 从 1 起算，包含查询栏，末行可写 "last"。quote 必须逐字摘自本轮 request。
- 若一句话指定多个组件同排，逐个列出实际 key 并使用同一个 position 和完整引文。原文同时要求等宽时附加 `"equalWidth":true`。
  明确要求单图占满整行时附加 `"fullWidth":true`，这时没有指定具体行位可省略 position。
- 原文只要求增加或使用某个组件时，可自主设计其位置，authorRows 只收录能被原文直接证实的位置。作者没有指定行位或整行宽度时返回空数组。根据自由设计生成的趋势行、筛选栏、指标顺序均写在 slots 或 queryRow 里。
