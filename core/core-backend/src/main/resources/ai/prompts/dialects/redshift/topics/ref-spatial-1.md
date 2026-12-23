# Spatial · AddBBox 至 ST_DistanceSphere

> 在 Amazon Redshift 查 Spatial 的参数、写法或返回结果时读。

### AddBBox

`AddBBox( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(AddBBox(ST_GeomFromText('POLYGON((0 0,1 0,0 1,0 0))')))`

### DropBBox

`DropBBox( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsText(DropBBox(ST_GeomFromText('POLYGON((0 0,1 0,0 1,0 0))')))`

### GeometryType

`GeometryType( geom )`

示例 `SELECT GeometryType(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'))`

### H3_Boundary

`H3_Boundary( index )`

示例 `SELECT ST_AsEWKT(H3_Boundary('8025fffffffffff'))`

### H3_Center

`H3_Center( index )`

示例 `SELECT H3_Center('8025fffffffffff')`

### H3_FromLongLat

`H3_FromLongLat( longitude , latitude , resolution )`

示例 `SELECT H3_FromLongLat(0, 0, 10)`

### H3_FromPoint

`H3_FromPoint( geom , resolution )`

示例 `SELECT H3_FromPoint(ST_GeomFromText('POINT(0 0)'), 10)`

### H3_IsValid

`H3_IsValid( index )`

示例 `SELECT H3_IsValid('8025fffffffffff')`

### H3_Polyfill

`H3_Polyfill( geom , resolution )`

示例 `SELECT H3_Polyfill(ST_GeomFromText('POLYGON((0 0, 0 1, 1 1, 1 0, 0 0))'), 4)`

### H3_Resolution

`H3_Resolution( index )`

示例 `SELECT H3_Resolution('8025fffffffffff')`

### H3_ToChildren

`H3_ToChildren( index , resolution )`

示例 `SELECT H3_ToChildren('85283473fffffff', 6)`

### H3_ToParent

`H3_ToParent( index , resolution )`

示例 `SELECT H3_ToParent('85283473fffffff', 0)`

### ST_AddPoint

`ST_AddPoint( geom1 , geom2 )`

返回 GEOMETRY。

### ST_Angle

`ST_Angle( geom1 , geom2 , geom3 )`

示例 `SELECT ST_Angle(ST_Point(1,1), ST_Point(0,0), ST_Point(1,0)) / Pi() * 180.0 AS angle`

### ST_Area

`ST_Area( geo )`

返回 DOUBLE PRECISION。

示例 `SELECT ST_Area(ST_GeomFromText('MULTIPOLYGON(((0 0,10 0,0 10,0 0)),((10 0,20 0,20 10,10 0)))'))`

### ST_AsBinary

`ST_AsBinary( geom )`

返回 VARBYTE。

示例 `SELECT ST_AsBinary(ST_GeomFromText('POLYGON((0 0,0 1,1 1,1 0,0 0))',4326))`

### ST_AsEWKB

`ST_AsEWKB( geom )`

返回 VARBYTE。

示例 `SELECT ST_AsEWKB(ST_GeomFromText('POLYGON((0 0,0 1,1 1,1 0,0 0))',4326))`

### ST_AsEWKT

`ST_AsEWKT( geo )`

返回 VARCHAR。

示例 `SELECT ST_AsEWKT(ST_GeomFromText('LINESTRING(3.141592653589793 -6.283185307179586,2.718281828459045 -1.414213562373095)', 4326))`

### ST_AsGeoJSON

`ST_AsGeoJSON( geo )`

返回 VARCHAR。

示例 `SELECT ST_AsGeoJSON(ST_GeomFromText('LINESTRING(3.141592653589793 -6.283185307179586,2.718281828459045 -1.414213562373095)'))`

### ST_AsHexEWKB

`ST_AsHexEWKB( geo )`

返回 VARCHAR。

示例 `SELECT ST_AsHexEWKB(ST_GeomFromText('POLYGON((0 0,0 1,1 1,1 0,0 0))',4326))`

### ST_AsHexWKB

`ST_AsHexWKB( geo )`

返回 VARCHAR。

示例 `SELECT ST_AsHexWKB(ST_GeomFromText('POLYGON((0 0,0 1,1 1,1 0,0 0))',4326))`

### ST_AsText

`ST_AsText( geo )`

返回 VARCHAR。

示例 `SELECT ST_AsText(ST_GeomFromText('LINESTRING(3.141592653589793 -6.283185307179586,2.718281828459045 -1.414213562373095)', 4326))`

### ST_Azimuth

`ST_Azimuth( point1 , point2 )`

示例 `SELECT ST_Azimuth(ST_Point(1,2), ST_Point(5,6))`

### ST_Boundary

`ST_Boundary( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_Boundary(ST_GeomFromText('POLYGON((0 0,10 0,10 10,0 10,0 0),(1 1,1 2,2 1,1 1))')))`

### ST_Buffer

`ST_Buffer( geom , distance )`

返回 GEOMETRY。

示例 `SELECT ST_AsEwkt(ST_Buffer(ST_GeomFromText('LINESTRING(1 2,5 2,5 8)'), 2))`

### ST_Centroid

`ST_Centroid( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_Centroid(ST_GeomFromText('LINESTRING(110 40, 2 3, -10 80, -7 9, -22 -33)', 4326)))`

### ST_Collect

`ST_Collect( geom1 , geom2 )`

示例 `SELECT ST_AsText(ST_Collect(ST_GeomFromText('LINESTRING(0 0,1 1)'), ST_GeomFromText('POLYGON((10 10,20 10,10 20,10 10))')))`

### ST_Contains

`ST_Contains( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Contains(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'))`

### ST_ContainsProperly

`ST_ContainsProperly( geom1 , geom2 )`

返回 BOOLEAN。

### ST_ConvexHull

`ST_ConvexHull( geom )`

返回 GEOMETRY。

示例 `SELECT ST_AsEWKT(ST_ConvexHull(ST_GeomFromText('LINESTRING(0 0,1 0,0 1,1 1,0.5 0.5)'))) as output`

### ST_CoveredBy

`ST_CoveredBy( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_CoveredBy(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'))`

### ST_Covers

`ST_Covers( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Covers(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'))`

### ST_Crosses

`ST_Crosses( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Crosses (ST_GeomFromText('polygon((0 0,10 0,10 10,0 10,0 0))'), ST_GeomFromText('multipoint(5 5,0 0,-1 -1)'))`

### ST_DWithin

`ST_DWithin( geom1 , geom2 , threshold )`

返回 BOOLEAN。

示例 `SELECT ST_DWithin(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 3,2 1,0 -3,-1 3))'),5)`

### ST_Dimension

`ST_Dimension( geom )`

示例 `SELECT ST_Dimension(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_Disjoint

`ST_Disjoint( geom1 , geom2 )`

返回 BOOLEAN。

示例 `SELECT ST_Disjoint(ST_GeomFromText('POLYGON((0 0,10 0,10 10,0 10,0 0),(2 2,2 5,5 5,5 2,2 2))'), ST_Point(4, 4))`

### ST_Distance

`ST_Distance( geo1 , geo2 )`

示例 `SELECT ST_Distance(ST_GeomFromText('POLYGON((0 2,1 1,0 -1,0 2))'), ST_GeomFromText('POLYGON((-1 -3,-2 -1,0 -3,-1 -3))'))`

### ST_DistanceSphere

`ST_DistanceSphere( geom1 , geom2 )`

示例 `SELECT ROUND(ST_DistanceSphere(ST_Point(-122, 47), ST_Point(-122.1, 47.1))/ 1000, 0)`
