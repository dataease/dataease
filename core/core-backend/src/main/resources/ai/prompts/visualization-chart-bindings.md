## 图表方案及数据口径

图表示例为 {"key":"c1","title":"...","type":"bar","datasetId":"D1","dimensions":[{"fieldId":"D1F1"}],"metrics":[{"fieldId":"D1F2","aggregation":"sum","unit":"元"}],"filters":[{"fieldId":"D1F3","operator":"eq","values":["paid"]}],"basis":"...","questions":[]}。datasetId、fieldId 使用本轮授权目录的确切别名。字段类型 0 为文本，1 为时间，2/3 为数值，4 为布尔，5 为地理，7 为 URL。basis 说明已核实的数据来源、指标、聚合、时间粒度、筛选、单位及选择依据。数据集中的实际定义优先于补充的已确认含义。不要用物理名称跨数据集匹配。每个缺少的业务口径只问一次。

已聚合字段用 aggregation="none"。系统计数字段仅可用 count。其他数值聚合支持 sum、avg、min、max、count、count_distinct；文本和时间指标只允许 count 与 count_distinct。一个订单对应多行时，订单数量用订单标识做 count_distinct。比率的分子总和与分母总和，应使用数据集已有的对应聚合字段。不得累加百分比或用简单平均冒充加权利润率。百分比指标用 unit="%"。percentPoints=true 表示按百分点存储（31.94 表示 31.94%），false 表示按小数存储（0.3194 表示 31.94%）。标度未知时请作者确认，将明确的答复写入 metric.percentPoints；确认前保留原值及其格式。不能凭名称或取值猜测标度。

时间维度可用 dateStyle 取 y、y_Q、y_M、y_W、y_M_d、y_M_d_H、y_M_d_H_m 或 y_M_d_H_m_s，其他类型省略 dateStyle。日期、币种、状态含义、筛选字面值均需有依据。只有要求或已确认的口径明确给出含义及值时，才添加固定筛选。支持 eq、not_eq、in、not_in、between。图表固定筛选与交互式查询默认值分别处理。

单图方案的 type 只接受 indicator、bar、line、pie、table、dual。各类型的字段如下：
- indicator 只需一个指标，无维度；pie 需要一个维度和一个指标。
- bar 和 line 可以有一个维度及一个或多个同单位指标，也可以有两个维度和一个指标。
- dual 需要一至两个维度及恰好两个指标。table 至少有一个维度和一个指标。
- 超过两种单位且需要拆图时明确询问。不要悄悄丢弃维度或指标。某张图未完成时，在该图的 questions 中提问，缺失的 datasetId 和相应绑定留空。仅当整份建议都受阻时使用顶层 questions；提示或限制写入 advice。
