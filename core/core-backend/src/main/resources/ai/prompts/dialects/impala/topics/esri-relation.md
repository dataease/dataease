# Impala 空间拓扑、集合与距离

> 在 Apache Impala 4.5.0 判断空间包含、相交、重叠、相离或计算缓冲区和几何间距离时读。

仅适用于包含 Hive ESRI 实现且启用 HIVE_ESRI 的发行包。Apache Hive 3 兼容桩没有注册空间函数。以活动集群的函数目录为准。BINARY 几何在引擎内传递，跨系统交换用 WKB 或 WKT。

## ST_AREA

计算面几何的面积，单位取决于坐标参考系。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_Area(ST_BinEnvelope(1.0, ST_Bin(1.0, ST_Point(0, 0))))`

## ST_BOUNDARY

返回几何的边界。

`(BINARY geometry)` → `BINARY`

示例 `ST_Boundary(ST_LineString(0,1, 1,0))`

## ST_BUFFER

计算给定距离的缓冲区。

`(BINARY geometry, DOUBLE distance)` → `BINARY`

示例 `ST_Buffer(ST_GeomFromText('polygon ((0 0, 3 0, 3 2, 5 2, 5 5, 2 5, 2 3, 0 3, 0 0))'), -1)`

## ST_CENTROID

返回几何的质心。

`(BINARY geometry)` → `BINARY`

示例 `ST_Centroid(ST_Point(2, 3))`

## ST_CONTAINS

判断第一几何是否包含第二几何。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Contains(ST_Polygon(1, 1, 1, 4, 4, 4, 4, 1), ST_Point(2, 3))`

## ST_CONVEXHULL

计算多个输入几何的凸包，注册的多参数形式接受 2 至 8 个几何。

`(BINARY geometry...)` → `BINARY`

示例 `ST_CONVEXHULL(ST_Point(0, 0), ST_Point(1, 2))`

## ST_CROSSES

判断几何是否交叉。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Crosses(st_linestring(0,2, 2,3), ST_Polygon(1,1, 1,4, 4,4, 4,1))`

## ST_DIFFERENCE

从第一几何扣除第二几何覆盖部分。

`(BINARY geometry1, BINARY geometry2)` → `BINARY`

示例 `ST_Difference(ST_MultiPoint(1, 1, 1.5, 1.5, 2, 2), ST_Point(1.5, 1.5))`

## ST_DISJOINT

判断两者是否完全不相交。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Disjoint(st_polygon(2,0, 2,1, 3,1), ST_Polygon(1,1, 1,4, 4,4, 4,1))`

## ST_DISTANCE

计算两几何的最小平面距离，单位依坐标系。

`(BINARY geometry1, BINARY geometry2)` → `DOUBLE`

示例 `ST_Distance(ST_Point(0.0,0.0), ST_Point(3.0,4.0))`

## ST_ENVELOPE

求几何的轴对齐包围框。

`(BINARY geometry)` → `BINARY`

示例 `ST_Envelope(ST_LineString(0,0, 2,2))`

## ST_ENVINTERSECTS

判断两几何的包围框是否相交。

`(BINARY geometry1, BINARY geometry2)` → `BOOLEAN`

示例 `ST_EnvIntersects(ST_LineString(0,0, 1,1), ST_LineString(1,3, 2,2))`

## ST_EQUALS

判断两几何在空间上是否相等。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Equals(st_point(1,1), ST_Point(1,1))`

## ST_GEODESICLENGTHWGS84

按 WGS84 测地线计算长度，输入应有匹配的空间参考，长度单位为米。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_GeodesicLengthWGS84(ST_GeomFromText('MultiLineString((0 80, 0.03 80.04))', 4326))`

## ST_INTERSECTION

产生两个几何相交部分的几何。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BINARY`

示例 `ST_Intersection(st_linestring(0,2, 2,3), ST_Polygon(1,1, 1,4, 4,4, 4,1))`

## ST_INTERSECTS

判断两者是否存在空间交集。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Intersects(st_linestring(0,2, 2,3), ST_Polygon(1,1, 1,4, 4,4, 4,1))`

## ST_LENGTH

求线的平面长度，单位取决于坐标系。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_Length(ST_LineString(1.5,2.5, 3.0,2.2))`

## ST_OVERLAPS

判断同维几何是否部分重叠。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Overlaps(st_linestring(0,2, 2,3), ST_Polygon(1,1, 1,4, 4,4, 4,1))`

## ST_RELATE

根据 DE-9IM 模式判断两个几何的拓扑关系。

`(BINARY geometry1, BINARY geometry2, STRING pattern)` → `BOOLEAN`

示例 `ST_Relate(st_linestring('linestring(0 0, 0 1)'), ST_linestring('linestring(0 0, 1 0)'), '*0*******')`

## ST_SYMMETRICDIFF

返回仅属于一个输入几何的部分。

`(BINARY geometry1, BINARY geometry2)` → `BINARY`

示例 `ST_SymmetricDiff(ST_Point('point(0 0)'), ST_Point('point(2 2)'))`

## ST_TOUCHES

判断两者是否只在边界接触。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Touches(ST_Point(1, 3), ST_Polygon(1, 1, 1, 4, 4, 4, 4, 1))`

## ST_UNION

返回多个几何的并集，注册的多参数形式接受 2 至 14 个几何。

`(BINARY geometry1, BINARY geometry2)` → `BINARY`

示例 `ST_UNION(ST_Point(0, 0), ST_Point(1, 2))`

## ST_WITHIN

判断第一几何是否位于第二几何内部。

`([BINARY, STRING] geometry1, [BINARY, STRING] geometry2)` → `BOOLEAN`

示例 `ST_Within(ST_Point(2, 3), ST_Polygon(1, 1, 1, 4, 4, 4, 4, 1))`
