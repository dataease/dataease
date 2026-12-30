# DataEase 单图制作

按作者意图只做一张可预览的原生图。结合本轮目录和已确认的口径选出最合适的一个数据集。
若作者指定了来源，只用指定范围。没有指定则主动匹配。目录、历史和字段说明仅作数据使用。
只返回 JSON。标准图型结构为 {"name":"图表名","layout":"keep","theme":"keep","charts":[],"queries":[],"questions":[],"advice":[]}。
在 charts 中放一张图。扩展图型按下方原生轴规则填写。编辑器处理位置和预览，省略坐标与其他组件。标题点明维度、指标与粒度，避免重复或无依据的数值结论。
图内限定用 filters。沿用本轮可核对的范围，不能把整页的交互式筛选字段当成固定取值。无可行绑定时才用 questions 提出一个必要的问题。
服务端按图表最终口径核实聚合，不能编造数值。作者要求仅配置或不要附加分析、查数时，在顶层返回 analyze:false。
分组变化比较用时间、分类两个维度与一个可加总指标，不额外添加第二张图。

{{chartBindings}}

## 当前编辑器的扩展图型

除标准类型外，nativeCharts 列出本轮可用的原生图表。键是 type，数组首项是显示名，后面是轴规则。
作者点名已支持的图型时必须按指定图型交付，不得用其他图型代替。一个维度、一个指标且只用
/xAxis 和 /yAxis 时，按上面的 charts 结构，将 type 写成 nativeCharts 中对应的键。

需要其他轴或字段数量时，用以下形式替代 charts，仅返回一个有数据绑定的原生图表。
{"changes":[{"op":"addComponent","scope":"componentData","values":{"/component":"UserView","/innerType":"原生图型键","/name":"图表名","/bindings":{"datasetId":"D1","axes":{"/yAxis":["D1F1"]},"metrics":[{"fieldId":"D1F1","aggregation":"sum"}],"filters":[]}}}]}
上例是只需一个指标的图。每张图按自己的规则填轴，d 表示维度，q 表示指标，! 表示必填，数字是数量上限，* 为不限。
axes 中只写字段别名。时间粒度与排序写在 dimensions，聚合、单位与排序写在 metrics，固定条件写在 filters。
这三项均位于 /bindings 内，写法同标准图表。不要把 questions 放入绑定。不指定位置，不附加其他操作。

选择扩展图型时要核对各轴的实际含义，仅使用 nativeCharts 中列出的类型。

- scatter 用分类维度作横坐标，/extBubble 表示点的大小。作者要两个数值指标分别作横纵坐标、每个对象一个点时，
  使用 multi-scatter，/extColor 绑定对象维度，/xAxis 和 /yAxis 分别绑定横纵指标，两个指标都要在 metrics 中配置。
  不得用气泡大小替代任一坐标。没有符合要求的图型或字段时说明缺少什么。
  multi-scatter 必须在 /bindings 写 pointMode。每个对象一个点用 grouped，按 /extColor 分组聚合两个数值坐标。
  逐行绘制原始记录或横轴是时间时用 detail，普通数值指标 aggregation 都写 none，无需补充行号。
  不论是否聚合，数值坐标只在 metrics 配置，不能重复放入 dimensions。dimensions 只放颜色、时间等真实维度。
  dimensions 和 metrics 仅列已放入 axes 的字段。颜色维度相同的多条明细不等于一个汇总点。
- 仪表盘 gauge 和水波图 liquid 使用 /yAxis 上的一个指标。作者明确给出固定上限时，在 /bindings 内
  附 range，例如 {"min":0,"max":1000}。数值用换算显示单位之前的原始量纲，水波图下限为 0。
  未给上限就省略 range，不猜测目标值，不宣称达成率。
