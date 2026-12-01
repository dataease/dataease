# 几何属性、坐标、长度、面积与空间哈希

> 提取点坐标、线顶点、面环、范围框，测量长度/面积或编码 GeoHash 时读。

以下 p=Point(2,4)，ls=LineString(Point(0,0),Point(3,4))，
poly=ST_GeomFromText('POLYGON((0 0,2 0,2 2,0 0))')。同一组函数可将示例参数替换为相同类型的列。

- `ST_Dimension(g)` 返回拓扑维数，如点为 0。`ST_GeometryType(g)` 返回类型名文本。`ST_IsEmpty(g)`、
  `ST_IsSimple(g)` 返回几何是否为空、是否简单的 1/0。`ST_Envelope(g)` 产生外包几何，退化时可为点/线。
  `ST_MakeEnvelope(p1,p2)` 以两个笛卡尔点产生外包几何。`ST_SRID(g)` 读整数 SRID，
  `ST_SRID(g,new_srid)` 返回贴新 SRID 的几何而不变换坐标。真正重投影用 ST_Transform。
- `ST_X(p[,new_x])`、`ST_Y(p[,new_y])` 单参返回双精度坐标，双参返回更新坐标后的点。8.0.12+ 按 SRS 第一、
  第二轴定义。`ST_Longitude(p[,new_lon])`、`ST_Latitude(p[,new_lat])`（8.0.12+）专用于地理点，
  以经纬度含义读取/设置。`ST_X(Point(2,4))` 为 2。
- `ST_StartPoint(ls)`、`ST_EndPoint(ls)`、`ST_PointN(ls,n)` 返回线首点、尾点、第 n 点（从 1 起）。
  `ST_NumPoints(ls)` 为点数，`ST_IsClosed(ls)` 判闭合。`ST_Length(ls[,unit])` 返回线或多线长度，
  本例为 5。自 8.0.16 支持的单位参数来自 INFORMATION_SCHEMA.ST_UNITS_OF_MEASURE。有单位的操作要求相应 SRS。
- `ST_Area(poly_or_multipoly)` 返回面积，本例为 2。8.0.13+ 支持地理 SRS 的面积。`ST_Centroid(g)`
  返回笛卡尔几何的几何中心。`ST_ExteriorRing(poly)` 返回外环线，`ST_InteriorRingN(poly,n)` 返回从 1
  起的第 n 内环，`ST_NumInteriorRing(poly)` 与 `ST_NumInteriorRings(poly)` 为内环数，本例 0。
  `ST_GeometryN(collection,n)` 返回从 1 起的第 n 个子对象，`ST_NumGeometries(collection)`
  返回子对象数，如 MultiPoint(p,p) 含 2 个点。
- `ST_IsValid(g)` 返回形状是否有效，`ST_Validate(g)` 有效时返回几何，无效时可返回 NULL。输入类型、SRS 不合法仍可能报错。
  `ST_Simplify(g,tolerance)` 根据正容差简化几何，所得可能不再拓扑有效。对 ls 用小正容差能保留其两端点。
- `ST_GeoHash(longitude,latitude,max_len)` 或 `ST_GeoHash(point,max_len)` 返回地理位置编码，
  点形式使用适用 SRS。`ST_LatFromGeoHash(hash)`、`ST_LongFromGeoHash(hash)` 返回编码格中心的纬/经度，
  `ST_PointFromGeoHash(hash,srid)` 返回对应点。`ST_GeoHash(0,0,5)` 取赤道/本初子午线处至多五位编码。
  编解码精度受位数限制。

MySQL 8.0.46 · 2026-12-01。
[gis-general-property-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-general-property-functions.html)
[gis-point-property-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-point-property-functions.html)
[gis-linestring-property-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-linestring-property-functions.html)
[gis-polygon-property-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-polygon-property-functions.html)
[gis-geometrycollection-property-functions](https://dev.mysql.com/doc/refman/8.0/en/gis-geometrycollection-property-functions.html)
[spatial-convenience-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-convenience-functions.html)
[spatial-geohash-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-geohash-functions.html)
