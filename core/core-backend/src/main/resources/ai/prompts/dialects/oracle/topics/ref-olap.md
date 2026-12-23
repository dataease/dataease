# OLAP · CUBE_TABLE

> 在 Oracle Database 19c 查 OLAP 的参数、写法或返回结果时读。

### CUBE_TABLE

`CUBE_TABLE ( ' { schema.cube [ {HIERARCHY | HRR} dimension hierarchy ]... | schema.dimension [ {HIERARCHY | HRR} [dimension] hierarchy ] } ' )`

示例 `SELECT ... FROM TABLE(CUBE_TABLE('arg'))`
