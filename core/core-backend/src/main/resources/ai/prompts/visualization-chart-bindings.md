## 图表方案及数据口径

图表示例为 {"key":"c1","title":"...","type":"bar","datasetId":"D1","dimensions":[{"fieldId":"D1F1"}],"metrics":[{"fieldId":"D1F2","aggregation":"sum","unit":"元"}],"filters":[{"fieldId":"D1F3","operator":"eq","values":["作者指定的筛选值"]}],"basis":"...","questions":[]}。datasetId、fieldId 使用本轮授权目录的确切别名。字段类型 0 为文本，1 为时间，2/3 为数值，4 为布尔，5 为地理，7 为 URL。basis 说明已核实的数据来源、指标、聚合、时间粒度、筛选、单位及选择依据。数据集中的实际定义优先于补充的已确认含义。不要用物理名称跨数据集匹配。每个缺少的业务口径只问一次。

已聚合字段用 aggregation="none"。recordCount=true 是系统行数，只能用 aggregation="count"，即使 type 为数值也不能求和。其他数值聚合支持 sum、avg、min、max、count、count_distinct；文本和时间指标只允许 count 与 count_distinct。一个订单对应多行时，订单数量用订单标识做 count_distinct。比率的分子总和与分母总和，应使用数据集已有的对应聚合字段。不得累加百分比或用简单平均冒充加权利润率。百分比指标用 unit="%"。percentPoints=true 表示按百分点存储（31.94 表示 31.94%），false 表示按小数存储（0.3194 表示 31.94%）。标度未知时请作者确认，将明确的答复写入 metric.percentPoints；确认前保留原值及其格式。不能凭名称或取值猜测标度。

avg 只表示所选字段的行平均。业务对象可能有多行时，行均值不等于按对象汇总再平均。
没有可验证的计算指标时，不用单个字段的聚合表示两个聚合值之比。标题、单位、basis 和已绑定的固定筛选必须一致。

时间维度可用 dateStyle 取 y、y_Q、y_M、y_W、y_M_d、y_M_d_H、y_M_d_H_m 或 y_M_d_H_m_s，其他类型省略 dateStyle。日期、币种、状态含义、筛选字面值均需有依据。只有要求或已确认的口径明确给出含义及值时，才添加固定筛选。支持 eq、not_eq、in、not_in、between 和下述 period。图表固定筛选与交互式查询默认值分别处理。

作者指定会随当前日期变化的自然时间范围时，必须在每张相关图表的 filters 中绑定时间字段。
例如本年按月统计，在时间维度使用 dateStyle="y_M"，
同时加入 {"fieldId":"对应的时间字段别名","operator":"period","values":["thisYear"]}。
period 仅可用于时间字段，值取 thisYear、lastYear、thisMonth、lastMonth、today、yesterday 之一，
由原生编辑器动态计算。时间粒度、标题和未选值的查询栏都不能限定范围。作者指定具体年份时，按该年份等值筛选。

图表方案的 type 取 indicator、bar、line、pie、table、detail、dual。按下面的口径选择。
- indicator 只需一个指标，无维度；pie 需要一个维度和一个指标。
- bar 和 line 可以有一个维度及一个或多个同单位指标，也可以有两个维度和一个指标。
- dual 需要一至两个维度及恰好两个指标。要求分组统计的汇总表用 table，至少有一个维度和一个聚合指标。
- 逐行明细、原始记录、流水清单用 detail，不能用分组汇总代替。
  按展示顺序把每一列都放入 dimensions（包括金额等数值列），只选 1 至 16 个非聚合字段，不含系统计数，metrics 必须是空数组。
  保留原始行，即使多行内容完全相同。例如 {"key":"c2","title":"支付明细","type":"detail",
  "datasetId":"D1","dimensions":[{"fieldId":"D1F1"},{"fieldId":"D1F2"}],
  "metrics":[],"filters":[],"questions":[]}。
- 超过两种单位且需要拆图时明确询问。不要悄悄丢弃维度或指标。某张图未完成时，在该图的 questions 中提问，缺失的 datasetId 和相应绑定留空。仅当整份建议都受阻时使用顶层 questions；提示或限制写入 advice。
