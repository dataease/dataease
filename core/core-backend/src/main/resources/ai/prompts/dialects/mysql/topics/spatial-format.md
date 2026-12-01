# 几何构造、WKT/WKB 与 GeoJSON

> 从坐标、文本、二进制或 GeoJSON 构造点线面，或需要空间格式和坐标轴顺序时读。

几何值携带 SRID。默认 0 表示无单位的笛卡尔平面。地理 SRS 如 4326 有轴顺序与经纬度范围约束。经纬度输入可显式指定
`'axis-order=long-lat'`。WKT 是文本表达，WKB 是二进制表达。以下示例的构造均返回 GEOMETRY 或对应子类型。

- `Point(x,y)` 从坐标构造点，`LineString(p1,p2,...)` 构造折线，
  `Polygon(outer_ring[,hole,...])` 要求每个环为闭合的线串。`MultiPoint(p,...)`、
  `MultiLineString(ls,...)`、`MultiPolygon(poly,...)` 收集同类几何，
  `GeomCollection([g,...])` 或 `GeometryCollection([g,...])` 可包含不同几何对象。
  `ST_AsText(LineString(Point(0,0),Point(2,0)))` 返回从 (0,0) 到 (2,0) 的线的 WKT。
- 下列函数按输入格式分别接受 `(wkt[,srid[,options]])` 或 `(wkb[,srid[,options]])`。
  同组同格式的名称互为别名。使用匹配的形状，例如 `ST_PointFromText('POINT(2 4)',0)` 得 SRID 0 的点。WKB 形式可用
  `ST_AsWKB(该几何)` 作为首参。options 可设 axis-order=lat-long、long-lat、srid-defined。

- 任意几何的 WKT 构造函数为 ST_GeomFromText、ST_GeometryFromText。
  WKB 构造函数为 ST_GeomFromWKB、ST_GeometryFromWKB。
- 点的 WKT 构造函数为 ST_PointFromText。
  WKB 构造函数为 ST_PointFromWKB。
- 折线的 WKT 构造函数为 ST_LineFromText、ST_LineStringFromText。
  WKB 构造函数为 ST_LineFromWKB、ST_LineStringFromWKB。
- 面的 WKT 构造函数为 ST_PolyFromText、ST_PolygonFromText。
  WKB 构造函数为 ST_PolyFromWKB、ST_PolygonFromWKB。
- 多点的 WKT 构造函数为 ST_MPointFromText、ST_MultiPointFromText。
  WKB 构造函数为 ST_MPointFromWKB、ST_MultiPointFromWKB。
- 多线的 WKT 构造函数为 ST_MLineFromText、ST_MultiLineStringFromText。
  WKB 构造函数为 ST_MLineFromWKB、ST_MultiLineStringFromWKB。
- 多面的 WKT 构造函数为 ST_MPolyFromText、ST_MultiPolygonFromText。
  WKB 构造函数为 ST_MPolyFromWKB、ST_MultiPolygonFromWKB。
- 几何集合族的 WKT 构造函数为 ST_GeomCollFromText、ST_GeometryCollectionFromText、ST_GeomCollFromTxt。
  WKB 构造函数为 ST_GeomCollFromWKB、ST_GeometryCollectionFromWKB。

`ST_AsText(g[,options])`（`ST_AsWKT`）给文本，`ST_AsBinary(g[,options])`（`ST_AsWKB`
）给字节，两者可指定同样的轴顺序选项。`ST_SwapXY(g)` 交换几何内每个坐标对，如
`ST_AsText(ST_SwapXY(Point(2,4)))` 得 POINT(4 2)。

`ST_AsGeoJSON(g[,max_decimal_digits[,options]])` 返回 GeoJSON 对象，options 的位控制
bbox/短或长 CRS。`ST_GeomFromGeoJSON(json[,options[,srid]])` 返回几何，默认 SRID 4326，
options 控制高维坐标拒绝或截为二维。`ST_AsGeoJSON(Point(2,4),2)` 表示 type=Point、
coordinates=[2,4]。SQL NULL 和非法几何、未知 SRS、类型不符可导致不同的 NULL 或报错，需按各函数及实际输入核对。

MySQL 8.0.46 · 2026-12-01。
[gis-mysql-specific-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-mysql-specific-functions.html)
[gis-wkt-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-wkt-functions.html)
[gis-wkb-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-wkb-functions.html)
[gis-format-conversion-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-format-conversion-functions.html)
[spatial-geojson-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-geojson-functions.html)
[gis-data-formats](https://dev.mysql.com/doc/refman/8.0/en/gis-data-formats.html)
