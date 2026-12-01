# Geometry Properties · BOUNDARY 至 ST_SRID

> 在 MariaDB 13.0.2 查 Geometry Properties 的参数、写法或返回结果时读。

### BOUNDARY

`BOUNDARY`

### DIMENSION

`DIMENSION`

### ENVELOPE

`ENVELOPE`

### GeometryN

`GeometryN`

### GeometryType

`GeometryType`

### IsClosed

`IsClosed`

### IsEmpty

`IsEmpty`

### IsRing

`IsRing`

### IsSimple

`IsSimple`

### NumGeometries

`NumGeometries`

### SRID

`SRID`

### ST_BOUNDARY

`ST_BOUNDARY(g) BOUNDARY(g)`

该示例返回 `MULTIPOINT(3 3,-3 3)`。

示例 `SELECT ST_AsText(ST_Boundary(ST_GeomFromText('LINESTRING(3 3,0 0, -3 3)')))`

### ST_DIMENSION

`ST_Dimension(g) Dimension(g)`

该示例返回 `1`。

示例 `SELECT Dimension(GeomFromText('LineString(1 1,2 2)'))`

### ST_ENVELOPE

`ST_ENVELOPE(g) ENVELOPE(g)`

该示例返回 `POLYGON((1 1,4 1,4 4,1 4,1 1))`。

示例 `SELECT AsText(ST_ENVELOPE(GeomFromText('LineString(1 1,4 4)')))`

### ST_GEOMETRYN

`ST_GeometryN(gc,N) GeometryN(gc,N)`

### ST_GEOMETRYTYPE

`ST_GeometryType(g) GeometryType(g)`

该示例返回 `POINT`。

示例 `SELECT GeometryType(GeomFromText('POINT(1 1)'))`

### ST_ISCLOSED

`ST_IsClosed(g) IsClosed(g)`

### ST_ISEMPTY

`ST_IsEmpty(g) IsEmpty(g)`

### ST_IsRing

`ST_IsRing(g) IsRing(g)`

### ST_IsSimple

`ST_IsSimple(g) IsSimple(g)`

### ST_NUMGEOMETRIES

`ST_NumGeometries(gc) NumGeometries(gc)`

### ST_RELATE

`ST_Relate(g1, g2, i)`

### ST_SRID

`ST_SRID(g) SRID(g)`

该示例返回 `101`。

示例 `SELECT SRID(GeomFromText('LineString(1 1,2 2)',101))`
