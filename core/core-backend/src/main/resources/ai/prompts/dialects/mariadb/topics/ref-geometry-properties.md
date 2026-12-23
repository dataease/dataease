# Geometry Properties · BOUNDARY 至 ST_SRID

> 在 MariaDB 13.0.2 读取坐标系标识 SRID、几何类型、维数、边界或集合中的一个几何时读。

### BOUNDARY

与 `ST_BOUNDARY` 等价。参数写法 `BOUNDARY(g)`。

### DIMENSION

与 `ST_DIMENSION` 等价。参数写法 `DIMENSION(g)`。

### ENVELOPE

与 `ST_ENVELOPE` 等价。参数写法 `ENVELOPE(g)`。

### GeometryN

与 `ST_GeometryN` 等价。参数写法 `GeometryN(gc,N)`。

### GeometryType

与 `ST_GeometryType` 等价。参数写法 `GeometryType(g)`。

### IsClosed

与 `ST_IsClosed` 等价。参数写法 `IsClosed(g)`。

### IsEmpty

与 `ST_IsEmpty` 等价。参数写法 `IsEmpty(g)`。

### IsRing

与 `ST_IsRing` 等价。参数写法 `IsRing(g)`。

### IsSimple

与 `ST_IsSImple` 等价。参数写法 `IsSimple(g)`。

### NumGeometries

与 `ST_NumGeometries` 等价。参数写法 `NumGeometries(gc)`。

### SRID

与 `ST_SRID` 等价。参数写法 `SRID(g)`。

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

读取几何携带的整数标识。MariaDB 13.0.2 的 ST_Distance 在平面上计算，即使标记 SRID 4326，结果仍以坐标单位表示。

该示例返回 `101`。

示例 `SELECT SRID(GeomFromText('LineString(1 1,2 2)',101))`
