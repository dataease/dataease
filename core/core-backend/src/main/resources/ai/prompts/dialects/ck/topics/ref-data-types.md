# data-types · Geometry 至 nothing

> 在 ClickHouse 查 data-types 的参数、写法或返回结果时读。

### Geometry

示例 `SELECT * FROM geo`

### IPv4

示例 `SELECT * FROM hits`

### IPv6

示例 `SELECT * FROM hits`

### LineString

示例 `SELECT l, toTypeName(l) FROM geo_linestring`

### MultiLineString

示例 `SELECT l, toTypeName(l) FROM geo_multilinestring`

### MultiPolygon

示例 `SELECT mpg, toTypeName(mpg) FROM geo_multipolygon`

### Point

示例 `SELECT p, toTypeName(p) FROM geo_point`

### Polygon

示例 `SELECT pg, toTypeName(pg) FROM geo_polygon`

### boolean

示例 `SELECT true AS col, toTypeName(col)`

### date

示例 `SELECT * FROM dt`

### date32

示例 `SELECT * FROM dt32`

### fixedstring

示例 `SELECT name`

### index

示例 `SELECT * FROM test.visits`

### nothing

示例 `SELECT toTypeName(array())`
