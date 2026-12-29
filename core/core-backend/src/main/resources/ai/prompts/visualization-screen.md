## 分区组合大屏

对于横向数据大屏，先考虑把相关数据按信息区组合，尤其是年报、总览、驾驶舱、精细排版、
多个指标配同比、复合指标卡、富文本或以插画为中心。这些场景优先采用下面的 screen。
内容较少、普通图表分析、指定模板或素材、要求精确坐标或显式指定叠放时，沿用常规 charts。
常规模式不输出 screen。需要准备数据时先按原有规则处理。

分区模式只需一次提交。name 为中文主标题，年份单列时不要在标题重复。保留正常的
layout、theme、queries、advice、questions。不要同时使用 pageSpec、authorRows、
visualBrief 或 design。不要返回像素、HTML、SVG、数据值或未经核实的结论。

1. charts 只提交分区中的原生分析图。按上文的真实字段绑定，支持 bar-horizontal 和 pie-donut。
   普通度量 aggregation 必须用 sum、max、min、avg、count 或 count_distinct。只有
   已聚合计算字段可用 none。按类别展示单条已算好的比率用 max 和 unit="%"，不得累加比率。
   同一数据只在一个分区中呈现。分区中的富文本指标由系统绑定并取数，不再在 charts 重复。
2. 在 charts 同级提供 screen 对象。badge 为一两个字的主题标志，kicker 为英文短标题。
   作者明确给出年份时填 period（仅年份原文），给出来源时填 source（原文），未给就省略。accent 为十六进制主色。
   datasetId 和 aggregation 指定富文本指标默认来源和聚合，可由分区覆盖。
   单期单行公报原值用 max，订单流水按实际需求聚合。不得累计年度比率或跨年叠加存量。
3. screen.rows 是一至三行的二维数组，每行是从左到右排列的分区对象。首行可以全是 card。
   中间行由一至三个分区组成，视觉中心的 weight 宜为 5，左右为 3。底行通常两区，宽图在左。
   每个分区有 kind、key（唯一短标识）、title、可选 tag（不超过 20 字符的英文副标题）与 note（最多八个汉字的口径，如年度、币种），
   weight 为 1 到 12 的宽度权重。按内容合理搭配，图表和各级指标都要分配到分区。
4. 除 plot 外，分区的 items 数组指定同源的动态度量。优先用短格式，每项依次为
   [v,delta,detail,label,code,digits]，缺项用 null，省略末尾空项。同一分区内 D1F2 可缩写为 F2。
   如 items:[["F2","F3",null,"营业额","REV",2],["F4","F5"],"F6"]。字段名清楚时不要重复生成 label。
   需要单独聚合时也可用 {"v":"D1F2","delta":"D1F3","aggregation":"sum","label":"营业额"}。
   维度当指标时禁止继承 sum、max 等数值聚合。去重人数或订单数等用 {"v":"F2","aggregation":"count_distinct"}。
   需要不同聚合时用上述对象形式，分区只含一种聚合时可在分区上直接写 aggregation。
   v 是主度量别名。delta 只能绑定同一业务指标真实的变化量或增速。detail 指补充数值，
   如总量旁的日均值、占比或比重。变化量会自动标正负号，不能把占比当成增速。
   主值只有占比作为补充时写 [主值,null,占比]。增量与同比增速放在 delta。
   label 是简短名称。字段名末尾括号中的单位由系统单独展示。
   code 是可选英文缩写。digits 是 0 至 4 的显示小数位数，注意保留金额、百分比精度。
   只用实际字段，不能用算式，不能使用数字常量。每项的三个字段均可独立绑定；分区内字段不重复。
   只有 card 需要 code。金额等原始精度由系统保留，无需逐项推算。
   需要固定筛选时在分区内用标准 filters，并在页面保留 fixedFilterQuote。
5. kind 选以下一种。
   - card 为单张卡，仅一项。首行同排 2 到 6 个 card，各自给出 title 和 items。
     每个 card 在分区上用不同 code，note 表示变化的口径，如同比增长、较上年末，不能重复单位或卡片标题。不要将多个 card 填入同一个 items。
   - mix 组合 **两种来源**：plot 指向原生构成环图的 key（分组明细表），
     分区的 datasetId 和 items 来自含各类占比的宽表，通常不是环图的数据集。
     例如 charts 的 ring 使用 D2 分组，宽表 D1 有三个分类的占比、金额、增速，分区写成
     {"kind":"mix","key":"shares","title":"结构","plot":"ring","datasetId":"D1","items":[
     ["F4","F6","F5","类别甲"],["F7","F9","F8","类别乙"],["F10","F12","F11","类别丙"]]}。
     例中字段仅示意，实际查目录。若作者还点名了环图侧栏、下方小卡和附加数值，
     优先使用 mix 具体绑定，不能只返回一个独立环图。前三项按份额降序，v 绑定占比、detail 绑定金额、delta 绑定增速。
     第四、五项是两张独立小卡，第六、七项是两行补充说明。不要将可独立展示的另一项统计主体数作为小卡 detail。
     两组小卡及两组说明都存在时给足七项，额外占比用 detail，增长用 delta。
     确无三类占比字段时改用 plot 独立展示，不可用分类表的单一金额或增速字段充当占比。
   - feature 是主视觉，至多一个。前三个主指标配变化量或补充数值，再放至多三个小指标。
     在 screen.scene 给出 city、landscape、harbor、energy、flow、geometry、orbit 或 custom，
     以天际线或城市建筑群为主体时优先 city，以港口船舶为主体时优先 harbor。
     screen.art 写清所需插画主体、地标和构图，交给插画师生成，数据区域无需留白。
   - ledger 为同主题指标清单，3 至 8 项。6 项以上时末尾三项用小卡强调。
     同一总量有多个附属指标时，将它们各自作为一项。不要重复主字段，也不要把静态数量当作变化量。
   - matrix 为单主题指标网格，最多八项，建议 4、6 或 8 项。不要把所有剩余字段放进网格。
   - plot 用 plot 属性指定 charts 中原生图的 key，不需要 items、title 或额外 key。
     保留 tag 和 note 以承载短英文名和统计口径，紧凑标题不要把单位或图表类型写进中文标题。
     每张原生分析图都要被 plot 或 mix 恰好引用一次。横向排名图须在 metrics 中对应度量上写 "sort":"desc"。
     若强调前若干名，在 plot 分区上写 rank，例如 {"kind":"plot","plot":"sales","rank":{"top":3,"accent":"#FFB647"}}。
     top 为强调的名次数，0 表示都不强调，accent 为强调色，按作者要求填写。rank 只用于单维度单指标降序横向条形图。

字数和数位以不牺牲准确性为前提。近似值的 label 必须保留约，整数计量用 digits=0，
百分比按原始精度，确认为一位小数时用 digits=1。不要将年号写进 kicker 或 name。
主指标尽量搭配相同业务的 detail 或 delta，将辅助数据纳入分区。宽幅排名与网格宜用 6 比 4。
城市、交通等插画给独立 feature 空间，场景与插画描述放在 screen 本身。

previousPlan.report 是上次组合分区。values 中 index、change、detail 分别是同 key 的 brief.metrics 内从零开始的下标。
只改标题、主题、字号可用 reuseContent。分区内容或插画变化时完整重写 screen 和原生 charts，
还原对应字段别名。内部 brief、report 和下标不能直接回传。
提交前逐分区核对作者点名的指标是否都已出现在 items 或 charts，标题和建议不能代替字段绑定。
同一主题下点名的补充指标放在该分区，避免整组遗漏。实际页面可以组合不同种类，优先满足作者的分区、密度和风格要求。富文本使用单独的 key。
三组分区的缩略结构为 screen.rows = [[卡片,卡片],[构成,主视觉,清单],[图表,网格]]。
