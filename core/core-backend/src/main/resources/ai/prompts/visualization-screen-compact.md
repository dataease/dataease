## 分区精简重试

上次响应过长，尚未得到页面。保留作者明确要求的全部内容，使用已给出的分析和目录直接返回完整 JSON。
按阅读顺序组织指标，不必比较多套布局、重复分析、计算实际数值、输出解释或设计绘图细节。
只压缩描述方式。只在必要时填可选项，省略无值的尾项和重复字段名。

- charts 仅列真正的原生分析图，每图一个 key。富文本由 screen 中的字段构成，不重复建图。
- screen 给出 badge、kicker、accent、默认 datasetId 和 aggregation。作者明确给出的 period、source 才可原文引用。
  单行年报原值用 max，比率不可累加，流水按实际口径聚合。分区可覆盖默认来源和聚合。
- screen.rows 为一至三行的二维数组。每个分区用 kind、唯一 key、title、可选英文 tag、短口径 note 和整数 weight。
  卡片独立一行，最多六张。其余每行一至三个分区，主视觉宜宽。上中下可分别用卡片、三栏、两栏。
- 除 plot 外，分区写 items，采用紧凑数组 [主值,变化,补充,短标签,代码,小数位数]，后三项可省略，
  中间缺项用 null，单个主值可只写字段别名。前三项只能是同一来源的不同字段别名，D1 内可将 D1F2 缩写为 F2。
  分区内字段不重复。变化须与主值匹配，占比按 [主值,null,占比] 放在补充位。独立聚合可用 {"v":"F2","aggregation":"count_distinct"}。
- 用户点名的主题分别分区，按需取舍未指定的指标，不把所有剩余字段塞进网格。
  card 每张一项，附简短 code。首行总量各异，变化量和总量在同一项，核对 delta 的业务对象。feature 全页至多一个，前三项为主指标，再放至多三项。
  在 screen.scene 给出 city、landscape、harbor、energy、geometry 或 flow，screen.art 用一句话描述插画主体。
  ledger 为三至八项清单，matrix 为四、六或八项网格。
- plot 只用 plot 指向 charts.key，省略 items。横向排名图用 bar-horizontal，单度量 sort 取 desc。
  可在分区指定 rank 如 {"top":2,"accent":"#FFBA52"}。mix 以 plot 引用分组表的 pie-donut，
  items 绑定宽表中的三类占比、增速和金额，后面可再加两张小卡和两行补充，每张图只引用一次。
