# coordinates · geoDistance 至 pointInPolygon

> 在 ClickHouse 查 coordinates 的参数、写法或返回结果时读。

### geoDistance

地球表面上两点之间的距离，单位为米。

示例 `SELECT geoDistance(38.8976, -77.0366, 39.9496, -75.1503) AS geoDistance`

### greatCircleAngle

两点之间的球心角，单位为度。

示例 `SELECT greatCircleAngle(0, 0, 45, 0) AS arc`

### greatCircleDistance

地球表面上两个点之间的距离 (单位：米) 。

示例 `SELECT greatCircleDistance(55.755831, 37.617673, -55.755831, -37.617673) AS greatCircleDistance`

### pointInEllipses

如果该点位于至少一个椭圆内部，则返回 1；否则返回 0。

示例 `SELECT pointInEllipses(10., 10., 10., 9.1, 1., 0.9999)`

### pointInPolygon

如果点在多边形内，则返回 1，否则返回 0。

示例 `SELECT pointInPolygon((3., 3.), [(6, 0), (8, 4), (5, 8), (0, 2)]) AS res`
