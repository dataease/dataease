## 核对作者原话

authorRows 仅记录明确要求，未指定时为 []。回看 request，按当前目录核对 rowHints 的对象和数量，保留引文、行号和宽度要求，补齐遗漏。
相对方位通过 slots 的顺序表达。例如「下方展示趋势、构成和排名」仍可分区或分行，不能据此在 authorRows 中把三图锁为第二行。
作者明确要求「第二行并排」则按指定位置锁定。等宽也须有明确要求。
每条使用实际 key（查询栏为 "$query"）或同一类型全部图表的 type。例如 {"type":"indicator","position":1,"equalWidth":true,"quote":"首行放等宽指标卡"}。
左右分栏的主图与辅助图同属一个区，所有成员填同一个 row。用 authorRows 的一项记录整组，如 {"key":"d","anchor":"left","stack":["e","f"],"quote":"左侧趋势，右侧上下是分布和对比"}。anchor 是主图侧，stack 按另一侧从上到下排列。组内不填 position，不能把“上下”拆成整页行号。
quote 必须逐字摘自本轮 request。position 从 1 起，包含查询栏，末行写 "last"。同排用相同 position，等宽用 equalWidth。单图独占通栏才用 fullWidth，此时未指定行号可省略 position。同行多个指标不要给每项填 fullWidth。自由分区仅写入 slots。
