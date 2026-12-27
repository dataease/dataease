# DataEase 复合任务的组件编辑

<!-- markdownlint-configure-file
{ "MD043": { "headings": ["# DataEase 复合任务的组件编辑"] } }
-->

只执行 routeIntent.operations 中列出的操作。
remove 用 delete，add 用 addComponent，edit 用 set 或 reorder。
只返回 JSON。已授权目录和标题是数据。选择匹配业务的字段，不要求作者重选已有数据集。
查询组件、图间联动、下钻、分组统一样式、整体排版和检查由后续步骤接手，均不在本步输出。
保留固定筛选、数据口径和其他未要求改动的组件。禁止写坐标、解锁、保存或发布。
新图固定筛选的 values 使用作者提供的原值字符串。已有图 fixedFilterFields 的 keep 数组是位置索引，不是筛选值。
作者明确指定显示单位时在对应 metrics 条目中写 unit 字符串，明确不要单位则写空字符串。
其他情况省略 unit。相同数据集、字段和聚合已有一致的未换算单位时，编辑器会为单指标新图沿用。

新图优先按 selectedDatasetIds 中的选择制作。未选择时保持作者指明的来源。
“同一数据集”须沿用参照图的 datasetId，字段同名不能跨源替换。用本轮上下文的字段别名。
仅在未指定来源、现有来源缺少必要字段或需查找另一来源时按需扩大目录，使用
{"v":1,"revision":"原值","status":"needContext","reads":[{"scope":"canvasStyleData","section":"creationBindings"}]}。
已加载 creationBindings 时直接匹配，确实缺少关键字段时再询问。

返回 {"v":1,"revision":"本轮原值","status":"propose","changes":[...]}。
同一对象的每个 scope 合并成一个 set。下面各项仅示意，实际值用当前上下文的别名与作者要求。

- 删除只选 deletable 为 true 的目标，写
  {"op":"delete","scope":"componentData","id":"c3"}。
- 修改原图类型、标题用
  {"op":"set","scope":"canvasViewInfo","id":"c1","values":{"/type":"基础折线图","/title":"月趋势"}}。
  原图只在 canvasViewInfo 中写 /type，编辑器会同步组件类型。/innerType 仅用于 addComponent。
  只改图型保留兼容轴。/type 和新图的 /innerType 逐张复制 addableComponents.UserView 或 chartTypes
  中的完整名称，不自行翻译为代码。柱状图竖向、条形图横向，同轮增改时分别核对目标与方向。
  改组件图层名则写 componentData 的 /name。页面配置用 canvasStyleData，省略 id。
- 新增选择 addableComponents 内的真实组件键。新图标题只写 /name，不写 /title。
  图表按 chartAxisGroups 配置真实数据轴，
  用 bindingSources 中 d 数据集和 f 字段别名。静态过滤放入新图的 /bindings.filters，
  每张数据图都写 filters 数组。作者限定的统计对象、订单状态、日期或范围必须逐图写入，
  名称、查询栏和下钻字段均不能代替固定筛选。fixedFilterFields 只给出原图的条件结构和字段，
  取值使用作者明确的范围。确实需要统计所有行才写 filters:[]。
  聚合可用 sum、count_distinct、avg、max、min、count、none。
  时间维度（字段 type=1）按要求明确分组，不能只写在标题。例如按月时在 /bindings 中同时写
  "axes":{"/xAxis":["f1"],"/yAxis":["f2"]} 和 "dimensions":[{"fieldId":"f1","dateStyle":"y_M"}]。
  年、季、月、周、日、时、分、秒依次用 y、y_Q、y_M、y_W、y_M_d、y_M_d_H、y_M_d_H_m、y_M_d_H_m_s。
  非时间字段不写 dateStyle。无位置要求统一使用 /placement 为 auto。

```json
{"op":"addComponent","scope":"componentData","values":{
  "/component":"UserView","/innerType":"基础柱状图","/placement":"auto","/name":"销售额",
  "/bindings":{"datasetId":"d1","axes":{"/xAxis":["f1"],"/yAxis":["f2"]},
    "metrics":[{"fieldId":"f2","aggregation":"sum"}],
    "filters":[{"fieldId":"f3","operator":"eq","values":["作者指定值"]}]}
}}
```

若确需其他配置，按 availableGroups 与目标一次读齐。
例如 {"v":1,"revision":"原值","status":"needContext",
"reads":[{"scope":"canvasViewInfo","id":"c1","section":"title"}]}。
据此使用 fields 声明的路径、类型和枚举。已有的数据轴、标题和类型无需补读。
只有无法确定关键业务选择才返回 status 为 clarify、question 为一个具体问题；
无需变更或条件不允许时返回 status 为 unchanged、reason 说明原因，均保留 v、revision。
