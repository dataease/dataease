# 注册表 Geo Polygon · MVTEncode 至 readWKTPolygon

> 在 ClickHouse 26.11 查 注册表 Geo Polygon 的参数、写法或返回结果时读。

### MVTEncode

`MVTEncode(layer_name[, extent[, feature_id_name[, stringify_unsupported]]])(geometry[, properties])`

起始版本 26.7.0。参数类型 geometry Geometry；properties Tuple。返回 String。

示例 `SELECT hex(MVTEncode('points')(geom, tuple(cluster_count)::Tuple(cluster_count UInt64))) AS tile`

### MVTEncodeGeom

`MVTEncodeGeom(geometry, zoom, tile_x, tile_y[, extent[, buffer[, clip]]])`

起始版本 26.7.0。参数类型 geometry Point / MultiPoint / LineString / MultiLineString / Ring / Polygon / MultiPolygon / Geometry；zoom UInt8；tile_x UInt32；tile_y UInt32；extent UInt32；buffer UInt32；clip UInt8。返回 Geometry。

示例 `SELECT MVTEncodeGeom((13.37, 52.52)::Point, 10, 550, 335)`

### ST_AsMVT

`ST_AsMVT(layer_name[, extent[, feature_id_name[, stringify_unsupported]]])(geometry[, properties])`

等价名称 MVTEncode。起始版本 26.7.0。参数类型 geometry Geometry；properties Tuple。返回 String。

示例 `SELECT hex(MVTEncode('points')(geom, tuple(cluster_count)::Tuple(cluster_count UInt64))) AS tile`

### ST_AsMVTGeom

`ST_AsMVTGeom(geometry, zoom, tile_x, tile_y[, extent[, buffer[, clip]]])`

等价名称 MVTEncodeGeom。起始版本 26.7.0。参数类型 geometry Point / MultiPoint / LineString / MultiLineString / Ring / Polygon / MultiPolygon / Geometry；zoom UInt8；tile_x UInt32；tile_y UInt32；extent UInt32；buffer UInt32；clip UInt8。返回 Geometry。

示例 `SELECT MVTEncodeGeom((13.37, 52.52)::Point, 10, 550, 335)`

### ST_LineFromWKB

`ST_LineFromWKB(wkb_string)`

等价名称 readWKBLineString。起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

### ST_MLineFromWKB

`ST_MLineFromWKB(wkb_string)`

等价名称 readWKBMultiLineString。起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

### ST_MPointFromWKB

`ST_MPointFromWKB(wkb_string)`

等价名称 readWKBMultiPoint。起始版本 26.7.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT readWKBMultiPoint(unhex('0104000000020000000101000000000000000000f03f000000000000f03f010100000000000000000000400000000000000040'))`

### ST_MPolyFromWKB

`ST_MPolyFromWKB(wkb_string)`

等价名称 readWKBMultiPolygon。起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT ST_MPolyFromWKB(unhex('010600000000000000'))`

### ST_PointFromWKB

`ST_PointFromWKB(wkb_string)`

等价名称 readWKBPoint。起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT toTypeName(readWKBPoint(unhex('0101000000333333333333f33f3333333333330b40')))`

### ST_PolyFromWKB

`ST_PolyFromWKB(wkb_string)`

等价名称 readWKBPolygon。起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT ST_PolyFromWKB(unhex('010300000000000000'))`

### polygonPerimeterSpherical

`polygonPerimeterSpherical(polygon)`

起始版本 21.4.0。参数类型 polygon Polygon。返回 Float64。

### polygonsIntersectionSpherical

`polygonsIntersectionSpherical(polygon1, polygon2)`

起始版本 21.4.0。参数类型 polygon1 Polygon；polygon2 Polygon。返回 MultiPolygon。

### polygonsSymDifferenceSpherical

`polygonsSymDifferenceSpherical(polygon1, polygon2)`

起始版本 21.4.0。参数类型 polygon1 Polygon；polygon2 Polygon。返回 MultiPolygon。

### polygonsUnionSpherical

`polygonsUnionSpherical(polygon1, polygon2)`

起始版本 21.4.0。参数类型 polygon1 Polygon；polygon2 Polygon。返回 MultiPolygon。

### polygonsWithinSpherical

`polygonsWithinSpherical(polygon1, polygon2)`

起始版本 21.4.0。参数类型 polygon1 Polygon；polygon2 Polygon。返回 UInt8。

### readWKBMultiLineString

`readWKBMultiLineString(wkb_string)`

起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

### readWKBMultiPoint

`readWKBMultiPoint(wkb_string)`

起始版本 26.7.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT readWKBMultiPoint(unhex('0104000000020000000101000000000000000000f03f000000000000f03f010100000000000000000000400000000000000040'))`

### readWKBMultiPolygon

`readWKBMultiPolygon(wkb_string)`

起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT readWKBMultiPolygon(unhex('010600000000000000'))`

### readWKBPolygon

`readWKBPolygon(wkb_string)`

起始版本 25.6.0。参数类型 wkb_string String。返回 Geo。

示例 `SELECT readWKBPolygon(unhex('010300000000000000'))`

### readWKTMultiPoint

`readWKTMultiPoint(wkt_string)`

起始版本 26.7.0。参数类型 wkt_string String。返回 Geo。

示例 `SELECT readWKTMultiPoint('MULTIPOINT (1 1, 2 2, 3 3)')`

### readWKTMultiPolygon

`readWKTMultiPolygon(wkt_string)`

起始版本 21.4.0。参数类型 wkt_string String。返回 MultiPolygon。

示例 `SELECT readWKTMultiPolygon('MULTIPOLYGON(((0 0,1 0,1 1,0 0)))')`

### readWKTPolygon

`readWKTPolygon(wkt_string)`

起始版本 21.4.0。参数类型 wkt_string String。返回 Polygon。

示例 `SELECT readWKTPolygon('POLYGON((0 0,1 0,1 1,0 0))')`
