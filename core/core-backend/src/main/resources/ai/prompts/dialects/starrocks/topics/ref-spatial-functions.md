# spatial functions · ST_AsText,ST_AsWKT 至 ST_Y

> 在 StarRocks 3.5 查询 spatial functions 的参数、写法或返回值时读。

### ST_AsText,ST_AsWKT

`VARCHAR ST_AsText(GEOMETRY geo)`

将一个几何图形转化为 WKT（Well Known Text）的表示形式。

### ST_Circle

`GEOMETRY ST_Circle(DOUBLE center_lng, DOUBLE center_lat, DOUBLE radius)`

将一个 WKT(Well Known Text)转化为地球球面上的一个圆。

### ST_Contains

`BOOL ST_Contains(GEOMETRY shape1, GEOMETRY shape2)`

判断几何图形 `shape1` 是否完全能够包含几何图形 `shape2`。

### ST_Distance_Sphere

`DOUBLE ST_Distance_Sphere(DOUBLE x_lng, DOUBLE x_lat, DOUBLE y_lng, DOUBLE x_lat)`

计算地球两点之间的球面距离，单位是「米」。

### ST_GeometryFromText,ST_GeomFromText

`GEOMETRY ST_GeometryFromText(VARCHAR wkt)`

将一个 WKT（Well Known Text）转化为对应的内存的几何形式。

### ST_LineFromText,ST_LineStringFromText

`GEOMETRY ST_LineFromText(VARCHAR wkt)`

将一个 WKT（Well Known Text）转化为一个 Line 形式的内存表现形式。

### ST_Point

`POINT ST_Point(DOUBLE x, DOUBLE y)`

通过给定的 X 坐标值、Y 坐标值返回对应的 Point，当前这个值只在球面集合上有意义，X/Y 对应的是经度/纬度(longitude/latitude)。

### ST_Polygon,ST_PolyFromText,ST_PolygonFromText

`GEOMETRY ST_Polygon(VARCHAR wkt)`

将一个 WKT（Well Known Text）转化为对应的多边形内存形式。

### ST_X

`DOUBLE ST_X(POINT point)`

当 point 是一个合法的 POINT 类型时，返回对应的 X 坐标值。

### ST_Y

`DOUBLE ST_Y(POINT point)`

当 point 是一个合法的 POINT 类型时，返回对应的 Y 坐标值。
