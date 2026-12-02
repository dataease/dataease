# geometry · areaCartesian 至 perimeterSpherical

> 在 ClickHouse 查 geometry 的参数、写法或返回结果时读。

### areaCartesian

`areaCartesian(geom)`

* 数值 — 对象在坐标系单位中的面积。Float64。

示例 `SELECT areaCartesian(geom) FROM geo_dst`

### areaSpherical

`areaSpherical(geom)`

返回球面几何对象的面积，结果类型为 Float64。

示例 `SELECT areaSpherical(geom) FROM geo_dst`

### perimeterCartesian

`perimeterCartesian(geom)`

* 数值 — 对象在该坐标系下的周长，单位与坐标系一致。Float64。

示例 `SELECT perimeterCartesian(geom) FROM geo_dst`

### perimeterSpherical

`perimeterSpherical(geom)`

* 数值 — 周长。Float64。

示例 `SELECT perimeterSpherical(geom) FROM geo_dst`
