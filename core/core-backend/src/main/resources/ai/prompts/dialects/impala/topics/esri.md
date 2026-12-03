# Impala 空间坐标、环与几何属性

> 在 Apache Impala 4.5.0 获取坐标、测量值、包围范围、空间参考 ID、点数或多边形内环时读。

仅适用于包含 Hive ESRI 实现且启用 HIVE_ESRI 的发行包。Apache Hive 3 兼容桩没有注册空间函数。以活动集群的函数目录为准。BINARY 几何在引擎内传递，跨系统交换用 WKB 或 WKT。

## ST_BIN

按给定网格大小求点所属格子的整数 ID。

`([BIGINT, DOUBLE] binsize, [BINARY, STRING] point)` → `BIGINT`

示例 `ST_Bin(1.0, ST_Point(0, 0))`

## ST_BINENVELOPE

按网格大小和点或格子 ID 返回格子包围框。

`([BIGINT, DOUBLE] binsize, [BINARY, STRING] point)` / `([BIGINT, DOUBLE] binsize, BIGINT bin_id)` → `BINARY`

示例 `ST_BinEnvelope(1.0, ST_Bin(1.0, ST_Point(0, 0)))`

## ST_COORDDIM

返回坐标维数，包含 Z 或 M 时与平面的两维不同。

`(BINARY geometry)` → `INT`

示例 `ST_CoordDim(ST_Point(0., 3.))`

## ST_DIMENSION

返回拓扑维度，点、线、面的维度分别是 0、1、2。

`(BINARY geometry)` → `INT`

示例 `ST_Dimension(ST_Point(0,0))`

## ST_ENDPOINT

取线的末端点。

`(BINARY geometry)` → `BINARY`

示例 `ST_ENDPOINT(ST_LineString(0, 0, 1, 2))`

## ST_EXTERIORRING

取多边形的外环。

`(BINARY polygon)` → `BINARY`

示例 `ST_ExteriorRing(ST_Polygon(1,1, 1,4, 4,1))`

## ST_GEOMETRYN

取集合中的第 N 个几何。

`(BINARY geometry, INT n)` → `BINARY`

示例 `ST_GeometryN(ST_GeomFromText('multipoint (10 40, 40 30, 20 20, 30 10)'), 3)`

## ST_GEOMETRYTYPE

返回几何类型名称。

`(BINARY geometry)` → `STRING`

示例 `ST_GeometryType(ST_Point(0, 0))`

## ST_INTERIORRINGN

取多边形指定的内环。

`(BINARY polygon, INT n)` → `BINARY`

示例 `ST_InteriorRingN(ST_Polygon('polygon ((0 0, 8 0, 0 8, 0 0), (1 1, 1 5, 5 1, 1 1))'), 1)`

## ST_IS3D

检查几何是否具有 Z 坐标。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_Is3D(ST_Point(0., 3.))`

## ST_ISCLOSED

判断线的首尾是否闭合。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_IsClosed(ST_LineString(0.,0., 3.,4.))`

## ST_ISEMPTY

检查几何是否为空。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_IsEmpty(ST_Point(0,0))`

## ST_ISMEASURED

检查几何是否含 M 测量值。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_IsMeasured(ST_Point(0., 3.))`

## ST_ISRING

判断线是否为环。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_ISRING(ST_LineString(0, 0, 1, 1, 2, 0, 0, 0))`

## ST_ISSIMPLE

判断几何是否简单，例如线是否自相交。

`(BINARY geometry)` → `BOOLEAN`

示例 `ST_IsSimple(ST_Point(0,0))`

## ST_M

取点的 M 测量值。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_M(ST_Point('point m(0. 3. 1)'))`

## ST_MAXM

取几何 M 测量值的最大值。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MaxM(ST_Point('point m(0. 3. 1)'))`

## ST_MAXX

取几何范围的最大 X。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MaxX(ST_Point(1,2))`

## ST_MAXY

取几何范围的最大 Y。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MaxY(ST_Point(1,2))`

## ST_MAXZ

取几何范围的最大 Z。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MaxZ(ST_PointZ(0., 3., 1))`

## ST_MINM

取几何 M 测量值的最小值。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MinM(ST_Point('point m(0. 3. 1)'))`

## ST_MINX

取几何范围的最小 X。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MinX(ST_Point(1,2))`

## ST_MINY

取几何范围的最小 Y。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MinY(ST_GeomFromGeoJson('{"type":"LineString", "coordinates":[[1,2], [3,4]]}'))`

## ST_MINZ

取几何范围的最小 Z。

`(BINARY geometry)` → `DOUBLE`

示例 `ST_MinZ(ST_PointZ(0., 3., 1))`

## ST_NUMGEOMETRIES

统计集合内的几何个数。

`(BINARY geometry)` → `INT`

示例 `ST_NumGeometries(ST_GeomFromText('multipoint (10 40, 40 30, 20 20, 30 10)', 0))`

## ST_NUMINTERIORRING

统计多边形内环数。

`(BINARY polygon)` → `INT`

示例 `ST_NUMINTERIORRING(ST_Polygon(0, 0, 2, 0, 0, 2))`

## ST_NUMPOINTS

统计几何中的点。

`(BINARY linestring)` → `INT`

示例 `ST_NumPoints(ST_Polygon(1.5,2.5, 3.0,2.2, 2.2,1.1))`

## ST_POINTN

取线串的第 N 个点。

`(BINARY linestring, INT n)` → `BINARY`

示例 `ST_PointN(ST_GeomFromText('multipoint ((10 40), (40 30), (20 20), (30 10))', 0), 0)`

## ST_SETSRID

设置空间参考 ID。修改标识并不重新投影坐标。

`(BINARY geometry, INT srid)` → `BINARY`

示例 `ST_SetSRID(ST_LineString(0.0,0.0, 3.0,4.0), 0)`

## ST_SRID

读取几何的空间参考 ID。

`(BINARY geometry)` → `INT`

示例 `ST_SRID(ST_SetSRID(ST_Point(0, 0), 4326))`

## ST_STARTPOINT

取线的起点。

`(BINARY linestring)` → `BINARY`

示例 `ST_STARTPOINT(ST_LineString(0, 0, 1, 2))`

## ST_X

取点的 X 坐标。

`(BINARY point)` → `DOUBLE`

示例 `ST_X(ST_GeomFromGeoJson('{"type":"Point", "coordinates":[1.2, 2.4]}'))`

## ST_Y

取点的 Y 坐标。

`(BINARY point)` → `DOUBLE`

示例 `ST_Y(ST_GeomFromGeoJson('{"type":"Point", "coordinates":[1.2, 2.4]}'))`

## ST_Z

取点的 Z 坐标。

`(BINARY point)` → `DOUBLE`

示例 `ST_Z(ST_PointZ(0., 3., 1))`
