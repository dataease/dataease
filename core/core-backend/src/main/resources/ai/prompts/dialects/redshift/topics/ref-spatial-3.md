# Spatial · ST_IsValid 至 ST_X

> 在 Amazon Redshift 查 Spatial 的参数、写法或返回结果时读。

### ST_IsValid

`ST_IsValid( geom )`

返回 BOOLEAN。

### ST_Length

`ST_Length( geo )`

返回 DOUBLE PRECISION。

示例 `SELECT ST_Length(ST_GeomFromText('MULTILINESTRING((0 0,10 0,0 10),(10 0,20 0,20 10))'))`

### ST_LengthSphere

`ST_LengthSphere( geom )`

示例 `SELECT ST_LengthSphere(ST_GeomFromText('LINESTRING(10 10,45 45)'))`

### ST_LineFromMultiPoint

`ST_LineFromMultiPoint( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_LineFromMultiPoint(ST_GeomFromText('MULTIPOINT(0 0,10 0,10 10,5 5,0 5)',4326)))`

### ST_LineInterpolatePoint

`ST_LineInterpolatePoint( geom , fraction )`

示例 `SELECT ST_AsEWKT(ST_LineInterpolatePoint(ST_GeomFromText('LINESTRING(0 0, 5 5, 7 7, 10 10)'), 0.50))`

### ST_M

`ST_M( point )`

示例 `SELECT ST_M(ST_GeomFromEWKT('POINT M (1 2 3)'))`

### ST_MMax

`ST_MMax( geom )`

示例 `SELECT ST_MMax(ST_GeomFromEWKT('LINESTRING M (0 1 2, 3 4 5, 6 7 8)'))`

### ST_MMin

`ST_MMin( geom )`

示例 `SELECT ST_MMin(ST_GeomFromEWKT('LINESTRING M (0 1 2, 3 4 5, 6 7 8)'))`

### ST_MakeEnvelope

`ST_MakeEnvelope( xmin , ymin , xmax , ymax )`

示例 `SELECT ST_AsEWKT(ST_MakeEnvelope(2,4,5,7))`

### ST_MakeLine

`ST_MakeLine( geom1 , geom2 )`

示例 `SELECT ST_MakeLine(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'), ST_GeomFromText('LINESTRING(88.29 39.07,88.42 39.26,88.27 39.31,88.29 39.07)'))`

### ST_MakePoint

`ST_MakePoint( x , y )`

示例 `SELECT ST_AsText(ST_MakePoint(1,3))`

### ST_MakePolygon

`ST_MakePolygon( geom1 )`

示例 `SELECT ST_AsText(ST_MakePolygon(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)')))`

### ST_MemSize

`ST_MemSize( geom )`

示例 `SELECT ST_MemSize(ST_GeomFromText('GEOMETRYCOLLECTION(POLYGON((0 0,10 0,0 10,0 0)),LINESTRING(20 10,20 0,10 0))'))::varchar + ' bytes'`

### ST_Multi

`ST_Multi( geom )`

示例 `SELECT ST_AsEWKT(ST_Multi(ST_GeomFromText('MULTIPOINT((1 2),(3 4))', 4326)))`

### ST_NDims

`ST_NDims( geom )`

示例 `SELECT ST_NDims(ST_GeomFromText('LINESTRING(0 0,1 1,2 2,0 0)'))`

### ST_NPoints

`ST_NPoints( geo )`

返回 INTEGER。

示例 `SELECT ST_NPoints(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_NRings

`ST_NRings( geom )`

返回 INTEGER。

示例 `SELECT ST_NRings(ST_GeomFromText('MULTIPOLYGON(((0 0,10 0,0 10,0 0)),((0 0,-10 0,0 -10,0 0)))'))`

### ST_NumGeometries

`ST_NumGeometries( geom )`

示例 `SELECT ST_NumGeometries(ST_GeomFromText('MULTILINESTRING((0 0,1 0,0 5),(3 4,13 26))'))`

### ST_NumInteriorRings

`ST_NumInteriorRings( geom )`

返回 INTEGER。

示例 `SELECT ST_NumInteriorRings(ST_GeomFromText('POLYGON((0 0,100 0,100 100,0 100,0 0),(1 1,1 5,5 1,1 1),(7 7,7 8,8 7,7 7))'))`

### ST_NumPoints

`ST_NumPoints( geom )`

返回 INTEGER。

示例 `SELECT ST_NumPoints(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_Perimeter

`ST_Perimeter( geo )`

返回 DOUBLE PRECISION。

示例 `SELECT ST_Perimeter(ST_GeomFromText('MULTIPOLYGON(((0 0,10 0,0 10,0 0)),((10 0,20 0,20 10,10 0)))'))`

### ST_Point

`ST_Point( x , y )`

示例 `SELECT ST_AsText(ST_Point(5.0, 7.0))`

### ST_PointN

`ST_PointN( geom , index )`

示例 `SELECT ST_AsEWKT(ST_PointN(ST_GeomFromText('LINESTRING(0 0,10 0,10 10,5 5,0 5,0 0)',4326), 5))`

### ST_Points

`ST_Points( geom )`

示例 `SELECT ST_AsEWKT(ST_Points(ST_SetSRID(ST_GeomFromText('LINESTRING(1 0,2 0,3 0)'), 4326)))`

### ST_Polygon

`ST_Polygon( linestring , srid )`

示例 `SELECT ST_AsEWKT(ST_Polygon(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'),4356))`

### ST_RemovePoint

`ST_RemovePoint( geom , index )`

返回 GEOMETRY。

### ST_Reverse

`ST_Reverse( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_Reverse(ST_GeomFromText('LINESTRING(1 0,2 0,3 0,4 0)', 4326)))`

### ST_SRID

`ST_SRID( geom )`

示例 `SELECT ST_SRID(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)',4326))`

### ST_SetPoint

`ST_SetPoint( geom1 , index , geom2 )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(ST_SetPoint(ST_GeomFromText('LINESTRING(1 2, 3 2, 5 2, 1 2)'), 2, ST_GeomFromText('POINT(7 9)')))`

### ST_SetSRID

`ST_SetSRID( geom , srid )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_SetSRID(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'),50))`

### ST_Simplify

`ST_Simplify( geom , tolerance )`

示例 `SELECT ST_AsEWKT(ST_Simplify(ST_GeomFromText('LINESTRING(0 0,1 2,1 1,2 2,2 1)'), 1))`

### ST_StartPoint

`ST_StartPoint( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_StartPoint(ST_GeomFromText('LINESTRING(0 0,10 0,10 10,5 5,0 5)',4326)))`

### ST_Touches

`ST_Touches( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Touches(ST_GeomFromText('POLYGON((0 0,10 0,0 10,0 0))'), ST_GeomFromText('LINESTRING(20 10,20 0,10 0)'))`

### ST_Transform

`ST_Transform( geom , srid )`

示例 `SELECT ST_AsEWKT(ST_Transform(ST_GeomFromText('GEOMETRYCOLLECTION EMPTY', 3857), 4326))`

### ST_Union

`ST_Union( geom1 , geom2 )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_Union(ST_GeomFromText('POLYGON((0 0,100 100,0 200,0 0))'), ST_GeomFromText('POLYGON((0 0,10 0,0 10,0 0))')))`

### ST_Within

`ST_Within( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Within(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'))`

### ST_X

`ST_X( point )`

示例 `SELECT ST_X(ST_Point(1,2))`
