# spatial functions · ST_ANGLE 至 ST_Y

> 在 Apache Doris 3.x 查询 spatial functions 的参数、写法或返回值时读。

### ST_ANGLE

`ST_ANGLE( <point1>, <point2>, <point3>)`

输入三个点，第一条线表示是 `point1` 点为第一个端点，`point2` 点为第二个端点相连的直线，第二条线表示对是 `point1` 为第一个端点，`point2` 为第二个端点相连的直线，它们表示两条相交的线。返回第一条直线顺时针到第二条直线的夹角，每个端点坐标的 `x` 为纬度，都要求范围在[-180,180] ，每个坐标的 `y` 轴要求范围在[-90,90]。

示例 `SELECT ST_Angle(ST_Point(1, 0),ST_Point(0, 0),ST_Point(0, 1))`

### ST_ANGLE_SPHERE

`ST_ANGLE_SPHERE( <x_lng>, <x_lat>, <y_lng>, <y_lat>)`

计算地球表面上两点之间的圆心角（单位为度）。输入参数依次为点 X 的经度、点 X 的纬度、点 Y 的经度、点 Y 的纬度。 圆心角是指地球球心处，连接两点的弧所对的角度。

示例 `select ST_Angle_Sphere(116.35620117, 39.939093, 116.4274406433, 39.9020987219)`

### ST_AREA_SQUARE_KM

`ST_AREA_SQUARE_KM( <geo>)`

计算地球球面上闭合区域的面积，单位为平方千米。输入参数为表示地球表面区域的几何对象（如多边形、圆形、多面体等）。

示例 `SELECT ST_Area_Square_Km(ST_Polygon("POLYGON ((0 0, 1 0, 1 1, 0 1, 0 0))"))`

### ST_AREA_SQUARE_METERS

`ST_AREA_SQUARE_METERS( <geo>)`

计算地球球面上闭合区域的面积，单位为平方米。输入参数为表示地球表面区域的几何对象（如多边形、圆形、多面体等）。

示例 `SELECT ST_Area_Square_Meters(ST_Circle(0, 0, 1))`

### ST_ASBINARY

`ST_ASBINARY( <geo>)`

将一个几何图形转换为标准的 WKB (Well-Known Binary) 二进制表示形式。WKB 是一种用于表示地理空间数据的二进制格式，广泛应用于地理信息系统 (GIS) 中。

示例 `select ST_AsBinary(st_point(24.7, 56.7))`

### ST_ASTEXT

`ST_ASTEXT( <geo>)`

将一个几何图形转换为 WKT (Well-Known Text) 文本表示形式。WKT 是一种用于表示地理空间数据的文本格式，广泛应用于地理信息系统 (GIS) 中。

示例 `SELECT ST_AsText(ST_Point(24.7, 56.7))`

### ST_AZIMUTH

`ST_AZIMUTH( <point1>, <point2>)`

计算地球球面上两点之间的方位角（单位为弧度）。方位角是从起点（点 1）的真北方向线开始，顺时针旋转到两点连线的角度。

示例 `SELECT st_azimuth(ST_Point(1, 0),ST_Point(0, 0))`

### ST_CIRCLE

`ST_CIRCLE( <center_lng>, <center_lat>, <radius>)`

将一个 WKT（Well Known Text）转化为地球球面上的一个圆。

示例 `SELECT ST_AsText(ST_Circle(111, 64, 10000))`

### ST_CONTAINS

`ST_CONTAINS( <shape1>, <shape2>)`

判断一个几何图形（shape1）是否完全包含另一个几何图形（shape2）。若 shape1 包含 shape2 的所有点，则返回 1；否则返回 0。

示例 `SELECT ST_Contains(ST_Polygon("POLYGON ((0 0, 10 0, 10 10, 0 10, 0 0))"), ST_Point(5, 5))`

### ST_DISJOINT

`ST_DISJOINT( <shape1>, <shape2> )`

判断两个几何图形是否完全不相交（即没有任何公共点）。若两图形的边界、内部均无交集，则返回 `1`，否则返回 `0`。

示例 `SELECT ST_Disjoint(ST_Polygon("POLYGON ((0 0, 10 0, 10 10, 0 10, 0 0))"), ST_Point(5, 5))`

### ST_DISTANCE_SPHERE

`ST_DISTANCE_SPHERE( <x_lng>, <x_lat>, <y_lng>, <y_lat>)`

计算地球两点之间的球面距离，单位为 米。传入的参数分别为 X 点的经度，X 点的纬度，Y 点的经度，Y 点的纬度。

示例 `select st_distance_sphere(116.35620117, 39.939093, 116.4274406433, 39.9020987219)`

### ST_GEOMETRYFROMTEXT

`ST_GEOMETRYFROMTEXT( <wkt>)`

将一个 WKT（Well Known Text）转化为对应的内存的几何形式

示例 `SELECT ST_AsText(ST_GeometryFromText("POINT (1 1)"))`

### ST_GEOMETRYFROMWKB

`ST_GEOMETRYFROMWKB( <wkb>)`

将一个标准图形 WKB（Well-known binary）转化为对应的内存的几何形式

示例 `select ST_AsText(ST_GeometryFromWKB(ST_AsBinary(ST_Point(24.7, 56.7))))`

### ST_INTERSECTS

`ST_INTERSECTS( <shape1>, <shape2>)`

判断两个几何图形是否相交，即存在至少一个公共点（包括边界接触或内部重叠）

示例 `SELECT ST_Intersects(ST_Polygon("POLYGON ((0 0, 10 0, 10 10, 0 10, 0 0))"), ST_Point(5, 5))`

### ST_LINEFROMTEXT

`ST_LINEFROMTEXT( <wkt>)`

将一个 WKT（Well Known Text）转化为一个 Line 形式的内存表现形式

示例 `SELECT ST_AsText(ST_LineFromText("LINESTRING (1 1, 2 2)"))`

### ST_POINT

`ST_POINT( <x>, <y>)`

通过给定的 X 坐标值，Y 坐标值返回对应的 Point。

示例 `SELECT ST_AsText(ST_Point(24.7, 56.7))`

### ST_POLYGON

`ST_POLYGON( <wkt>)`

将 WKT（Well-Known Text）格式的字符串 转换为内存中的 多边形（Polygon）几何对象

示例 `SELECT ST_AsText(ST_Polygon("POLYGON ((0 0, 10 0, 10 10, 0 10, 0 0))"))`

### ST_TOUCHES

`ST_TOUCHES( <shape1>, <shape2>)`

Determine whether two geometric shapes have boundary contact only (i.e., there are common points on the boundaries, but no internal intersection). Specifically: Returns 1: shape1 is in contact with shape2. Returns 0: shape1 is not in contact with shape2.

### ST_X

`ST_X( <point>)`

当 point 是一个合法的 POINT 类型时，返回对应的 X 坐标值

示例 `SELECT ST_X(ST_Point(24.7, 56.7))`

### ST_Y

`ST_Y( <point>)`

当 point 是一个合法的 POINT 类型时，返回对应的 Y 坐标值。在地理空间场景中，Y 坐标通常对应 纬度（Latitude），取值范围为 [-90.0, 90.0]（单位：度）

示例 `SELECT ST_Y(ST_Point(24.7, 56.7))`
