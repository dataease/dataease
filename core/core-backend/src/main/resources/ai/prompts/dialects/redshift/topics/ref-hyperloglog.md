# HyperLogLog · HLL 至 HLL_CREATE_SKETCH

> 在 Amazon Redshift 查 HyperLogLog 的参数、写法或返回结果时读。

### HLL

`HLL ( aggregate_expression )`

返回 BIGINT。

示例 `SELECT hll(an_int) AS cardinality FROM a_table`

### HLL_CARDINALITY

`HLL_CARDINALITY ( hllsketch_expression )`

返回 BIGINT。

示例 `SELECT hll_cardinality(sketch) AS cardinality FROM hll_table`

### HLL_COMBINE

`HLL_COMBINE ( hllsketch_expression )`

返回 HLLSKETCH。

示例 `SELECT hll_combine(sketch) AS sketches FROM hll_table`

### HLL_COMBINE_SKETCHES

`HLL_COMBINE_SKETCHES ( hllsketch_expression1 , hllsketch_expression2 )`

返回 HLLSKETCH。

### HLL_CREATE_SKETCH

`HLL_CREATE_SKETCH ( aggregate_expression )`

返回 HLLSKETCH。

示例 `SELECT hll_create_sketch(an_int) AS sketch FROM a_table`
