# spatial functions · ST_AsText,ST_AsWKT 至 ST_Y

> 在 StarRocks 3.5 查经纬度、以米计算球面距离、判断地点是否在指定半径内，或从 WKT 构造几何时读。

### ST_AsText,ST_AsWKT

`VARCHAR ST_AsText(GEOMETRY geo)`

将一个几何图形转化为 WKT（Well Known Text）的表示形式。

### ST_Circle

`GEOMETRY ST_Circle(DOUBLE center_lng, DOUBLE center_lat, DOUBLE radius)`

用圆心的经度、纬度和以米计的半径构造球面上的圆。
例如 `ST_Contains(ST_Circle(0,0,1000), ST_Point(0.005,0))` 为 1；把点的经度改为 0.02 时为 0。

### ST_Contains

`BOOL ST_Contains(GEOMETRY shape1, GEOMETRY shape2)`

判断几何图形 `shape1` 是否完全能够包含几何图形 `shape2`。

### ST_Distance_Sphere

`DOUBLE ST_Distance_Sphere(DOUBLE lon1, DOUBLE lat1, DOUBLE lon2, DOUBLE lat2)`

按顺序提供两点各自的经度和纬度，坐标以度为单位，球面距离以米返回。`ST_Distance_Sphere(0,0,0,1)` 约为 111195 米。
这些是原生 SQL 函数；计算字段需要距离时可先在 SQL 数据集中生成数值列，再绑定该列。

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
