# WKT · AsText 至 WKT Definition

> 在 MariaDB 13.0.2 读取或输出 WKT 几何文本，以 POINT、LINESTRING 或 POLYGON 文本交换坐标时读。

### AsText

与 `ST_AsText` 等价。参数写法 `AsText(g)`。

### AsWKT

与 `ST_AsText` 等价。参数写法 `AsWKT(g)`。

### GeomCollFromText

与 `ST_GeomCollFromText` 等价。参数写法 `GeomCollFromText(wkt[,srid])`。

### GeomFromText

与 `ST_GeomFromText` 等价。参数写法 `GeomFromText(wkt[,srid])`。

### GeometryCollectionFromText

与 `ST_GeomCollFromText` 等价。参数写法 `GeometryCollectionFromText(wkt[,srid])`。

### GeometryFromText

与 `ST_GeomFromText` 等价。参数写法 `GeometryFromText(wkt[,srid])`。

### LineFromText

与 `ST_LineFromText` 等价。参数写法 `LineFromText(wkt[,srid])`。

### LineStringFromText

与 `ST_LineFromText` 等价。参数写法 `LineStringFromText(wkt[,srid])`。

### MLineFromText

`MLineFromText(wkt[,srid]) MultiLineStringFromText(wkt[,srid])`

### MPointFromText

`MPointFromText(wkt[,srid]) MultiPointFromText(wkt[,srid])`

### MPolyFromText

`MPolyFromText(wkt[,srid]) MultiPolygonFromText(wkt[,srid])`

### MultiLineStringFromText

与 `MLineFromText` 等价。参数写法 `MultiLineStringFromText(wkt[,srid])`。

### MultiPointFromText

与 `MPointFromText` 等价。参数写法 `MultiPointFromText(wkt[,srid])`。

### MultiPolygonFromText

与 `MPolyFromText` 等价。参数写法 `MultiPolygonFromText(wkt[,srid])`。

### PointFromText

与 `ST_PointFromText` 等价。参数写法 `PointFromText(wkt[,srid])`。

### PolyFromText

与 `ST_PolyFromText` 等价。参数写法 `PolyFromText(wkt[,srid])`。

### PolygonFromText

与 `ST_PolyFromText` 等价。参数写法 `PolygonFromText(wkt[,srid])`。

### ST_ASWKT

与 `ST_ASTEXT` 等价。参数写法 `ST_ASWKT(g)`。

### ST_AsText

`ST_AsText(g) AsText(g) ST_AsWKT(g) AsWKT(g)`

### ST_GeomCollFromText

`ST_GeomCollFromText(wkt[,srid]) ST_GeometryCollectionFromText(wkt[,srid]) GeomCollFromText(wkt[,srid]) GeometryCollectionFromText(wkt[,srid])`

### ST_GeomFromText

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid])`

### ST_GeometryCollectionFromText

与 `ST_GeomCollFromText` 等价。参数写法 `ST_GeometryCollectionFromText(wkt[,srid])`。

### ST_GeometryFromText

与 `ST_GeomFromText` 等价。参数写法 `ST_GeometryFromText(wkt[,srid])`。

### ST_LineFromText

`ST_LineFromText(wkt[,srid]) ST_LineStringFromText(wkt[,srid]) LineFromText(wkt[,srid]) LineStringFromText(wkt[,srid])`

### ST_LineStringFromText

与 `ST_LineFromText` 等价。参数写法 `ST_LineStringFromText(wkt[,srid])`。

### ST_PointFromText

`ST_PointFromText(wkt[,srid]) PointFromText(wkt[,srid])`

### ST_PolyFromText

`ST_PolyFromText(wkt[,srid]) ST_PolygonFromText(wkt[,srid]) PolyFromText(wkt[,srid]) PolygonFromText(wkt[,srid])`

### ST_PolygonFromText

与 `ST_PolyFromText` 等价。参数写法 `ST_PolygonFromText(wkt[,srid])`。

### WKT Definition

WKT 用几何类型名和坐标表示形状。例如 `ST_AsText(ST_GeomFromText('POINT(2 4)'))` 返回 POINT(2 4)。
