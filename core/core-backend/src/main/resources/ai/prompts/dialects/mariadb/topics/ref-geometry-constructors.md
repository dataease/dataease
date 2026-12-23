# Geometry Constructors · BUFFER 至 ST_UNION

> 在 MariaDB 13.0.2 从坐标、点或闭合线环构造几何，或需要缓冲区、交集、并集时读。

### BUFFER

与 `ST_BUFFER` 等价。参数写法 `BUFFER(g1,r)`。

### CONVEXHULL

与 `ST_CONVEXHULL` 等价。参数写法 `CONVEXHULL(g)`。

### GEOMETRYCOLLECTION

`GeometryCollection(g1,g2,...)`

### LINESTRING

`LineString(pt1,pt2,...)`

### MULTILINESTRING

`MultiLineString(ls1,ls2,...)`

### MULTIPOINT

`MultiPoint(pt1,pt2,...)`

### MULTIPOLYGON

`MultiPolygon(poly1,poly2,...)`

### POINT

`Point(x,y)`

### POLYGON

`Polygon(ls1,ls2,...)`

外环和孔均为闭合线环，孔位于外环内。例如 `SELECT ST_NumInteriorRings(ST_PolyFromText('POLYGON((0 0,4 0,4 4,0 4,0 0),(1 1,1 2,2 2,2 1,1 1))'))` 返回 1。

### PointOnSurface

与 `ST_PointOnSurface` 等价。参数写法 `PointOnSurface(g)`。

### ST_BUFFER

`ST_BUFFER(g1,r) BUFFER(g1,r)`

### ST_CONVEXHULL

`ST_ConvexHull(g) ConvexHull(g)`

### ST_INTERSECTION

`ST_INTERSECTION(g1,g2)`

### ST_POINTONSURFACE

`ST_PointOnSurface(g) PointOnSurface(g)`

### ST_SYMDIFFERENCE

`ST_SYMDIFFERENCE(g1,g2)`

### ST_UNION

`ST_UNION(g1,g2)`
