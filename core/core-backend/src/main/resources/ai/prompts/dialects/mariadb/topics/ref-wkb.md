# WKB · AsBinary 至 Well-Known Binary (WKB) Format

> 在 MariaDB 13.0.2 读取或输出 WKB 几何二进制，以字节串交换点、折线和多边形时读。

### AsBinary

与 `ST_AsBinary` 等价。参数写法 `AsBinary(g)`。

### AsWKB

与 `ST_AsBinary` 等价。参数写法 `AsWKB(g)`。

### GeomCollFromWKB

与 `ST_GeomCollFromWKB` 等价。参数写法 `GeomCollFromWKB(wkb[,srid])`。

### GeomFromWKB

与 `ST_GeomFromWKB` 等价。参数写法 `GeomFromWKB(wkb[,srid])`。

### GeometryCollectionFromWKB

与 `ST_GeomCollFromWKB` 等价。参数写法 `GeometryCollectionFromWKB(wkb[,srid])`。

### GeometryFromWKB

与 `ST_GeomFromWKB` 等价。参数写法 `GeometryFromWKB(wkb[,srid])`。

### LineFromWKB

与 `ST_LineFromWKB` 等价。参数写法 `LineFromWKB(wkb[,srid])`。

### LineStringFromWKB

与 `ST_LineFromWKB` 等价。参数写法 `LineStringFromWKB(wkb[,srid])`。

### MLineFromWKB

`MLineFromWKB(wkb[,srid]) MultiLineStringFromWKB(wkb[,srid])`

### MPointFromWKB

`MPointFromWKB(wkb[,srid]) MultiPointFromWKB(wkb[,srid])`

### MPolyFromWKB

`MPolyFromWKB(wkb[,srid]) MultiPolygonFromWKB(wkb[,srid])`

### MultiLineStringFromWKB

与 `MLineFromWKB` 等价。参数写法 `MultiLineStringFromWKB(wkb[,srid])`。

### MultiPointFromWKB

与 `MPointFromWKB` 等价。参数写法 `MultiPointFromWKB(wkb[,srid])`。

### MultiPolygonFromWKB

与 `MPolyFromWKB` 等价。参数写法 `MultiPolygonFromWKB(wkb[,srid])`。

### PointFromWKB

与 `ST_PointFromWKB` 等价。参数写法 `PointFromWKB(wkb[,srid])`。

### PolyFromWKB

与 `ST_PolyFromWKB` 等价。参数写法 `PolyFromWKB(wkb[,srid])`。

### PolygonFromWKB

与 `ST_PolyFromWKB` 等价。参数写法 `PolygonFromWKB(wkb[,srid])`。

### ST_AsBinary

`ST_AsBinary(g) AsBinary(g) ST_AsWKB(g) AsWKB(g)`

### ST_AsWKB

与 `ST_AsBinary` 等价。参数写法 `ST_AsWKB(g)`。

### ST_GeomCollFromWKB

`ST_GeomCollFromWKB(wkb[,srid]) ST_GeometryCollectionFromWKB(wkb[,srid]) GeomCollFromWKB(wkb[,srid]) GeometryCollectionFromWKB(wkb[,srid])`

### ST_GeomFromWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_GeometryCollectionFromWKB

与 `ST_GeomCollFromWKB` 等价。参数写法 `ST_GeometryCollectionFromWKB(wkb[,srid])`。

### ST_GeometryFromWKB

与 `ST_GeomFromWKB` 等价。参数写法 `ST_GeometryFromWKB(wkb[,srid])`。

### ST_LineFromWKB

`ST_LineFromWKB(wkb[,srid]) LineFromWKB(wkb[,srid]) ST_LineStringFromWKB(wkb[,srid]) LineStringFromWKB(wkb[,srid])`

### ST_LineStringFromWKB

与 `ST_LineFromWKB` 等价。参数写法 `ST_LineStringFromWKB(wkb[,srid])`。

### ST_PointFromWKB

`ST_PointFromWKB(wkb[,srid]) PointFromWKB(wkb[,srid])`

### ST_PolyFromWKB

`ST_PolyFromWKB(wkb[,srid]) ST_PolygonFromWKB(wkb[,srid]) PolyFromWKB(wkb[,srid]) PolygonFromWKB(wkb[,srid])`

### ST_PolygonFromWKB

与 `ST_PolyFromWKB` 等价。参数写法 `ST_PolygonFromWKB(wkb[,srid])`。

### Well-Known Binary (WKB) Format

WKB 使用二进制标记和坐标表示几何对象；从 WKB 还原几何用 ST_GeomFromWKB，转换回字节串用 ST_AsBinary。
