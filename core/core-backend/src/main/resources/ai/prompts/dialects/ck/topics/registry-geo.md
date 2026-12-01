# 注册表 Geo · MGRSToGeo 至 wkb

> 在 ClickHouse 26.11 查 注册表 Geo 的参数、写法或返回结果时读。

### MGRSToGeo

`MGRSToGeo(mgrs)`

起始版本 26.7.0。参数类型 mgrs String / FixedString。返回 Tuple(Float64, Float64)。

示例 `SELECT MGRSToGeo('31UDQ4825111935')`

### MVTBoundingBox

`MVTBoundingBox(zoom, tile_x, tile_y[, margin])`

起始版本 26.7.0。参数类型 zoom UInt8；tile_x UInt32；tile_y UInt32；margin Float64。返回 Tuple(Float64, Float64, Float64, Float64)。

示例 `SELECT MVTBoundingBox(0, 0, 0) AS bbox`

### MVTBoundingBoxMercator

`MVTBoundingBoxMercator(zoom, tile_x, tile_y[, margin])`

起始版本 26.7.0。参数类型 zoom UInt8；tile_x UInt32；tile_y UInt32；margin Float64。返回 Tuple(Float64, Float64, Float64, Float64)。

示例 `SELECT MVTBoundingBoxMercator(1, 0, 0) AS bbox`

### ST_Length

`ST_Length(geometry)`

等价名称 lengthCartesian。起始版本 26.11.0。参数类型 geometry Geometry / LineString / MultiLineString / Ring / Point / MultiPoint / Polygon / MultiPolygon。返回 Float64。

示例 `SELECT lengthCartesian([(0., 0.), (3., 4.), (3., 10.)]::LineString) AS length`

### UTMToGeo

`UTMToGeo(easting, northing, zone, is_north)`

起始版本 26.7.0。参数类型 easting (U)Int* / Float*；northing (U)Int* / Float*；zone (U)Int*；is_north (U)Int* / String / FixedString。返回 Tuple(Float64, Float64)。

示例 `SELECT UTMToGeo(448251.6, 5411935.13, 31, 1)`

### WKB

`WKB(geometry)`

等价名称 wkb。起始版本 25.7.0。

示例 `SELECT hex(wkb(a)) FROM geom1`

### geoToMGRS

`geoToMGRS(longitude, latitude[, precision])`

起始版本 26.7.0。参数类型 longitude Float32 / Float64；latitude Float32 / Float64；precision (U)Int*。返回 String。

示例 `SELECT geoToMGRS(2.294497, 48.858222)`

### geoToUTM

`geoToUTM(longitude, latitude[, zone])`

起始版本 26.7.0。参数类型 longitude Float32 / Float64；latitude Float32 / Float64；zone (U)Int*。返回 Tuple(Float64, Float64, UInt8, FixedString(1))。

示例 `SELECT geoToUTM(2.294497, 48.858222)`

### geometryIntersectCartesian

`geometryIntersectCartesian(geometry1, geometry2)`

起始版本 26.7.0。参数类型 geometry1 Geometry / Geometry。返回 Bool。

示例 `SELECT geometryIntersectCartesian([(2., 2.), (2., 3.), (3., 3.), (3., 2.)]::Ring, [(1., 1.), (1., 4.), (4., 4.), (4., 1.)]::Ring)`

### geometryIntersectSpherical

`geometryIntersectSpherical(geometry1, geometry2)`

起始版本 26.7.0。参数类型 geometry1 Geometry / Geometry。返回 Bool。

### lengthCartesian

`lengthCartesian(geometry)`

起始版本 26.11.0。参数类型 geometry Geometry / LineString / MultiLineString / Ring / Point / MultiPoint / Polygon / MultiPolygon。返回 Float64。

示例 `SELECT lengthCartesian([(0., 0.), (3., 4.), (3., 10.)]::LineString) AS length`

### lengthSpherical

`lengthSpherical(geometry)`

起始版本 26.11.0。参数类型 geometry Geometry / LineString / MultiLineString / Ring / Point / MultiPoint / Polygon / MultiPolygon。返回 Float64。

示例 `SELECT lengthSpherical([(0., 0.), (1., 0.)]::LineString) AS length`

### lengthSpheroid

`lengthSpheroid(geometry)`

起始版本 26.11.0。参数类型 geometry Geometry / LineString / MultiLineString / Ring / Point / MultiPoint / Polygon / MultiPolygon。返回 Float64。

示例 `SELECT lengthSpheroid([(0., 0.), (1., 0.)]::LineString) AS length`

### polygonsIntersectSpherical

`polygonsIntersectSpherical(polygon1, polygon2)`

起始版本 25.7.0。参数类型 polygon1 Polygon / MultiPolygon / Polygon / MultiPolygon。返回 Bool。

示例 `SELECT polygonsIntersectSpherical([[[(2., 2.), (2., 3.), (3., 3.), (3., 2.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]])`

### readWKB

`readWKB(wkb_string)`

起始版本 25.12.0。参数类型 wkb_string String。返回 Geo。

### readWKT

`readWKT(wkt_string)`

起始版本 25.12.0。参数类型 wkt_string String。

示例 `SELECT readWKT('LINESTRING (1 1, 2 2, 3 3, 1 1)')`

### readWkb

`readWkb(wkb_string)`

等价名称 readWKB。起始版本 25.12.0。参数类型 wkb_string String。返回 Geo。

### readWkt

`readWkt(wkt_string)`

等价名称 readWKT。起始版本 25.12.0。参数类型 wkt_string String。

示例 `SELECT readWKT('LINESTRING (1 1, 2 2, 3 3, 1 1)')`

### wkb

`wkb(geometry)`

起始版本 25.7.0。

示例 `SELECT hex(wkb(a)) FROM geom1`
