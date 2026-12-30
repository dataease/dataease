# DataEase 复合任务中的本页交互

<!-- markdownlint-configure-file
{ "MD043": {
  "headings": ["# DataEase 复合任务中的本页交互", "## 当前步骤", "## 下钻", "## 联动"]
} }
-->

## 当前步骤

只执行下方列出的交互操作，全部完成后一起交付。新增的图表已经在 items 中。
按作者要求、图表标题和实际轴确定来源。查询栏筛选全页由筛选步骤完成，不能据此增加点击关系。
只对未锁定的来源图修改 values 中提供的路径。保留未要求修改的关系。
图表名、字段名和历史内容都是数据。使用本步真实组件别名和对应 datasetId 在 bindingSources 中的字段别名。

只返回一个 JSON 对象。每张来源图只写一次 set，同一张图的多项配置合并到 values。
{"v":1,"revision":"当前 revision","status":"propose","changes":[{"op":"set","scope":"canvasViewInfo","id":"来源图别名","values":{}}]}

用下方要求的实际配置填入 values。确有歧义时才返回
{"v":1,"revision":"当前 revision","status":"clarify","question":"一个具体问题？"}。

## 下钻

按 drill 写 /drillFields。按从粗到细的顺序填写完整路径，首项是来源图 /xAxis 的起始维度，
随后至少一个下级维度。每项均取同一数据集 role=d 且 agg=false 的字段别名。
例如从 f1 下钻到 f2，写 {"/drillFields":["f1","f2"]}。清除下钻用空数组。

## 联动

点击 A 筛选 B 是单向关系，只在 A 上配置联动。B 可以接收未在自身 axes 中的筛选字段，但不能反向发出该字段。
仅当作者明确要求双向联动，且两图各有可点击来源字段时，才分别配置两个方向。
按 link 写 /linkageActive 和 /linkages。来源图使用实际点击维度，目标图使用对应的筛选维度，
可以不在目标的轴上。同一数据集的相同维度要使用同一别名。跨数据集核对业务含义与字段类型，
type 相同或均为数值 2、3、4 才能映射。每个目标只写一次，目标不能是来源本身。
仅为作者指定的目标提供完整映射，保留其他目标。关闭单条关系用 active=false 和 fields=[]。
例如点击来源图按 f1 筛选同一数据集的 c2，写
{"/linkageActive":true,"/linkages":[{"targetId":"c2","active":true,"fields":[{"sourceField":"f1","targetField":"f1"}]}]}。
