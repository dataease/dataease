# Impala 空间几何构造与格式转换

> 在 Apache Impala 4.5.0 从坐标、WKT、WKB 或 GeoJSON 创建空间数据或交换几何格式时读。

仅适用于包含 Hive ESRI 实现且启用 HIVE_ESRI 的发行包。Apache Hive 3 兼容桩没有注册空间函数。以活动集群的函数目录为准。BINARY 几何在引擎内传递，跨系统交换用 WKB 或 WKT。

## ST_ASBINARY

编码为标准 WKB，适合跨系统保存或传递。

`(BINARY geometry)` → `BINARY`

示例 `ST_AsBinary(ST_GeomFromText('point (10.02 20.01)'))`

## ST_ASGEOJSON

把几何转成 GeoJSON 文本。

`(BINARY geometry)` → `STRING`

示例 `ST_AsGeoJson(ST_Point(1.2, 2.4))`

## ST_ASJSON

把几何转成 ESRI JSON 文本。

`(BINARY geometry)` → `STRING`

示例 `ST_AsJson(ST_Polygon(1.5,2.5, 3.0,2.2, 2.2,1.1))`

## ST_ASSHAPE

导出 ESRI Shape 二进制格式。

`(BINARY geometry)` → `BINARY`

示例 `ST_AsShape(ST_Point(1, 2))`

## ST_ASTEXT

转换为 WKT 文本。

`(BINARY geometry)` → `STRING`

示例 `ST_AsText(ST_BinEnvelope(1.0, ST_Bin(1.0, ST_Point(0, 0))))`

## ST_GEOMCOLLECTION

从 WKT 创建几何集合，可给定空间参考 ID。

`(STRING wkt)` / `(STRING wkt, INT wkid)` → `BINARY`

示例 `ST_GeomCollection('GEOMETRYCOLLECTION (POINT (1 2))')`

## ST_GEOMFROMGEOJSON

解析 GeoJSON 为几何。

`(STRING geojson_string)` → `BINARY`

示例 `ST_GeomFromGeoJson('{"type":"Point", "coordinates":[1.2, 2.4]}')`

## ST_GEOMFROMJSON

解析 ESRI JSON 为几何。

`(STRING json_string)` → `BINARY`

示例 `ST_GeomFromJson('{"paths":[[[2.5,2.5],[8,0]]],"spatialReference":{"wkid":4326}}')`

## ST_GEOMFROMSHAPE

解析 ESRI Shape 字节，可传 SRID。

`(BINARY shape)` / `(BINARY shape, INT srid)` → `BINARY`

示例 `ST_GeomFromShape(ST_AsShape(ST_Point(1, 2)))`

## ST_GEOMFROMTEXT

读取 WKT，支持显式空间参考 ID。

`(STRING wkt)` / `(STRING wkt, INT srid)` → `BINARY`

示例 `ST_GeomFromText('polygon ((0 0, 0 10, 10 0, 0 0))')`

## ST_GEOMFROMWKB

解析标准 WKB，可给定 SRID。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_GeomFromWKB(ST_AsBinary(ST_GeomFromText('point (10.02 20.01)')))`

## ST_LINEFROMWKB

从标准 WKB 创建线串。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_LineFromWKB(ST_AsBinary(ST_GeomFromText('linestring (10 10, 20 20)')))`

## ST_LINESTRING

用 WKT 或成对的 X/Y 坐标创建线串。坐标重载最多 14 个实参。

`(DOUBLE point1, DOUBLE point2 [, DOUBLE pointN, DOUBLE pointM]*)` / `(STRING wkt)` → `BINARY`

示例 `ST_Linestring(10,10, 20,20)`

## ST_MLINEFROMWKB

从标准 WKB 创建多线串。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_MLineFromWKB(ST_AsBinary(ST_GeomFromText('multilinestring ((1 2, 2 1),(10 10, 20 20))')))`

## ST_MPOINTFROMWKB

从标准 WKB 创建多点。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_MPointFromWKB(ST_AsBinary(ST_GeomFromText('multipoint ((10 10), (20 20))')))`

## ST_MPOLYFROMWKB

从标准 WKB 创建多面。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_MPolyFromWKB(ST_AsBinary(ST_GeomFromText('multipolygon (((0 0, 1 0, 0 1, 0 0)), ((2 2, 1 2, 2 1, 2 2)))')))`

## ST_MULTILINESTRING

从 WKT 创建多线串。

`(STRING wkt)` → `BINARY`

示例 `ST_MultiLineString('multilinestring ((0 0, 3 4, 2 2), (6 2, 7 8))')`

## ST_MULTIPOINT

用 WKT 或一至七对坐标构造多点。

`(DOUBLE x1, DOUBLE y1, [, DOUBLE xn, DOUBLE yn])` / `(STRING wkt)` → `BINARY`

示例 `ST_MultiPoint('multipoint ((1 2))')`

## ST_MULTIPOLYGON

从 WKT 创建多面。

`(STRING wkt)` → `BINARY`

示例 `ST_MultiPolygon('multipolygon(((0 0, 2 0, 2 1, 1 1, 1 2, 0 2, 0 0)), ((3 1, 3 3, 1 3, 1 2, 2 2, 2 1, 3 1)))')`

## ST_POINT

由坐标或点 WKT 创建点。

`(DOUBLE x, DOUBLE y [, DOUBLE z [, DOUBLE m]])` / `(STRING wkt)` → `BINARY`

示例 `ST_Point(0, 0)`

## ST_POINTFROMWKB

从标准 WKB 创建点。

`(BINARY wkb)` / `(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_PointFromWKB(ST_AsBinary(ST_GeomFromText('point (10 10)')))`

## ST_POINTZ

创建带 Z 坐标的点，还可携带 M。

`(DOUBLE x, DOUBLE y, DOUBLE z [, DOUBLE m])` → `BINARY`

示例 `ST_PointZ(0., 3., 1)`

## ST_POLYFROMWKB

从标准 WKB 创建多边形。

`(BINARY wkb, INT srid)` → `BINARY`

示例 `ST_PolyFromWKB(ST_AsBinary(ST_GeomFromText('polygon ((0 0, 1 0, 0 1, 0 0))')))`

## ST_POLYGON

从 WKT 或至少三对 X/Y 坐标构造面，坐标形式最多七对。

`(DOUBLE x, DOUBLE y, [DOUBLE xn, DOUBLE yn]*)` / `(STRING wkt)` → `BINARY`

示例 `ST_Polygon('polygon ((0 0, 0 10, 10 0, 0 0))')`
