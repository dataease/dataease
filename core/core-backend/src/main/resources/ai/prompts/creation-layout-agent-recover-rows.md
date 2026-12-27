## 核对作者原话

authorRows 仅记录明确要求，未指定时为 []。回看 request，按当前目录核对 rowHints 的对象和数量，保留引文、行号和宽度要求，补齐遗漏。
相对方位通过 slots 的顺序表达。例如「下方展示趋势、构成和排名」仍可分区或分行，不能据此在 authorRows 中把三图锁为第二行。
作者明确要求「第二行并排」则按指定位置锁定。等宽也须有明确要求。
每条使用实际 key（查询栏为 "$query"）或同一类型全部图表的 type。例如 {"type":"indicator","position":1,"equalWidth":true,"quote":"首行放等宽指标卡"}。
quote 必须逐字摘自本轮 request。position 从 1 起，包含查询栏，末行写 "last"。同排用相同 position，等宽用 equalWidth。独占通栏用 fullWidth，此时未指定行号可省略 position。自由分区仅写入 slots。
