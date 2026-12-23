# uniqtheta-functions · uniqThetaIntersect 至 uniqThetaUnion

> 在 ClickHouse 查 uniqtheta-functions 的参数、写法或返回结果时读。

### uniqThetaIntersect

示例 `SELECT finalizeAggregation(uniqThetaIntersect(a, b)) AS a_intersect_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`

### uniqThetaNot

示例 `SELECT finalizeAggregation(uniqThetaNot(a, b)) AS a_not_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`

### uniqThetaUnion

示例 `SELECT finalizeAggregation(uniqThetaUnion(a, b)) AS a_union_b, finalizeAggregation(a) AS a_cardinality, finalizeAggregation(b) AS b_cardinality`
