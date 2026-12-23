# Spatial · ST_EndPoint 至 ST_IsSimple

> 在 Amazon Redshift 查 Spatial 的参数、写法或返回结果时读。

### ST_EndPoint

`ST_EndPoint( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_EndPoint(ST_GeomFromText('LINESTRING(0 0,10 0,10 10,5 5,0 5)',4326)))`

### ST_Envelope

`ST_Envelope( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(ST_Envelope(ST_GeomFromText('GEOMETRYCOLLECTION(POLYGON((0 0,10 0,0 10,0 0)),LINESTRING(20 10,20 0,10 0))')))`

### ST_Equals

`ST_Equals( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Equals(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'))`

### ST_ExteriorRing

`ST_ExteriorRing( geom )`

示例 `SELECT ST_AsEWKT(ST_ExteriorRing(ST_GeomFromText('POLYGON((7 9,8 7,11 6,15 8,16 6,17 7,17 10,18 12,17 14,15 15,11 15,10 13,9 12,7 9),(9 9,10 10,11 11,11 10,10 8,9 9),(12 14,15 14,13 11,12 14))')))`

### ST_Force2D

`ST_Force2D( geom )`

示例 `SELECT ST_AsEWKT(ST_Force2D(ST_GeomFromText('MULTIPOINT Z(0 1 2, EMPTY, 2 3 4, 5 6 7)')))`

### ST_Force3DM

`ST_Force3DM( geom )`

示例 `SELECT ST_AsEWKT(ST_Force3DM(ST_GeomFromText('MULTIPOINT Z(0 1 2, EMPTY, 2 3 4, 5 6 7)')))`

### ST_Force3DZ

`ST_Force3DZ( geom )`

示例 `SELECT ST_AsEWKT(ST_Force3DZ(ST_GeomFromText('MULTIPOINT M(0 1 2, EMPTY, 2 3 4, 5 6 7)')))`

### ST_Force4D

`ST_Force4D( geom )`

示例 `SELECT ST_AsEWKT(ST_Force4D(ST_GeomFromText('MULTIPOINT M(0 1 2, EMPTY, 2 3 4, 5 6 7)')))`

### ST_GeoHash

`ST_GeoHash( geom )`

返回 GEOMETRY。

示例 `SELECT ST_GeoHash(ST_GeomFromText('POINT(45 -45)'), 25) AS geohash`

### ST_GeoSquare

`ST_GeoSquare( geom )`

返回 BIGINT。

示例 `SELECT ST_GeoSquare(ST_Point(13.5, 52.5))`

### ST_GeogFromText

`ST_GeogFromText( wkt_string )`

示例 `SELECT ST_AsEWKT(ST_GeogFromText('POLYGON((0 0,0 1,1 1,10 10,1 0,0 0))'))`

### ST_GeogFromWKB

`ST_GeogFromWKB( wkb_string )`

示例 `SELECT ST_AsEWKT(ST_GeogFromWKB('01030000000100000005000000000000000000000000000000000000000000000000000000000000000000F03F000000000000F03F000000000000F03F000000000000F03F000000000000000000000000000000000000000000000000'))`

### ST_GeomFromEWKB

`ST_GeomFromEWKB( ewkb_string )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_GeomFromEWKB('0103000020E61000000100000005000000000000000000000000000000000000000000000000000000000000000000F03F000000000000F03F000000000000F03F000000000000F03F000000000000000000000000000000000000000000000000'))`

### ST_GeomFromEWKT

`ST_GeomFromEWKT( ewkt_string )`

返回 GEOMETRY。

### ST_GeomFromGeoHash

`ST_GeomFromGeoHash( geohash_string )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(ST_GeomFromGeoHash('9qqj7nmxncgyy4d0dbxqz0'))`

### ST_GeomFromGeoJSON

`ST_GeomFromGeoJSON( geojson_string )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_GeomFromGeoJSON('{"type":"Point","coordinates":[1,2]}'))`

### ST_GeomFromGeoSquare

`ST_GeomFromGeoSquare( geosquare )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(ST_GeomFromGeoSquare(797852))`

### ST_GeomFromText

`ST_GeomFromText( wkt_string )`

返回 GEOMETRY。

示例 `SELECT ST_GeomFromText('POLYGON((0 0,0 1,1 1,1 0,0 0))',4326)`

### ST_GeomFromWKB

`ST_GeomFromWKB( wkb_string )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(ST_GeomFromWKB('01030000000100000005000000000000000000000000000000000000000000000000000000000000000000F03F000000000000F03F000000000000F03F000000000000F03F000000000000000000000000000000000000000000000000'))`

### ST_GeometryN

`ST_GeometryN( geom , index )`

返回 GEOMETRY。

### ST_GeometryType

`ST_GeometryType( geom )`

示例 `SELECT ST_GeometryType(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_InteriorRingN

`ST_InteriorRingN( geom , index )`

示例 `SELECT ST_AsEWKT(ST_InteriorRingN(ST_GeomFromText('POLYGON((7 9,8 7,11 6,15 8,16 6,17 7,17 10,18 12,17 14,15 15,11 15,10 13,9 12,7 9),(9 9,10 10,11 11,11 10,10 8,9 9),(12 14,15 14,13 11,12 14))'),2))`

### ST_Intersection

`ST_Intersection( geom1 , geom2 )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_Intersection(ST_GeomFromText('polygon((0 0,100 100,0 200,0 0))'), ST_GeomFromText('polygon((0 0,10 0,0 10,0 0))')))`

### ST_Intersects

`ST_Intersects( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Intersects(ST_GeomFromText('POLYGON((0 0,10 0,10 10,0 10,0 0),(2 2,2 5,5 5,5 2,2 2))'), ST_GeomFromText('MULTIPOINT((4 4),(6 6))'))`

### ST_IsClosed

`ST_IsClosed( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsClosed(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'))`

### ST_IsCollection

`ST_IsCollection( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsCollection(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'))`

### ST_IsEmpty

`ST_IsEmpty( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsEmpty(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'))`

### ST_IsPolygonCCW

`ST_IsPolygonCCW( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsPolygonCCW(ST_GeomFromText('POLYGON((7 9,8 7,11 6,15 8,16 6,17 7,17 10,18 12,17 14,15 15,11 15,10 13,9 12,7 9),(9 9,10 10,11 11,11 10,10 8,9 9),(12 14,15 14,13 11,12 14))'))`

### ST_IsPolygonCW

`ST_IsPolygonCW( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsPolygonCW(ST_GeomFromText('POLYGON((7 9,8 7,11 6,15 8,16 6,17 7,17 10,18 12,17 14,15 15,11 15,10 13,9 12,7 9),(9 9,10 10,11 11,11 10,10 8,9 9),(12 14,15 14,13 11,12 14))'))`

### ST_IsRing

`ST_IsRing( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsRing(ST_GeomFromText('linestring(0 0, 1 1, 1 2, 0 0)'))`

### ST_IsSimple

`ST_IsSimple( geom )`

返回 BOOLEAN。

示例 `SELECT ST_IsSimple(ST_GeomFromText('LINESTRING(0 0,10 0,5 5,5 -5)'))`
