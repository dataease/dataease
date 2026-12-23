# Geometry Relations · CONTAINS 至 WITHIN

> 在 MariaDB 13.0.2 按真实形状判断包含或相交，计算平面距离、线长，或按经纬度求球面距离时读。

### CONTAINS

`Contains(g1,g2)`

### CROSSES

`Crosses(g1,g2)`

### DISJOINT

`Disjoint(g1,g2)`

### EQUALS

`Equals(g1,g2)`

### INTERSECTS

`INTERSECTS(g1,g2)`

### OVERLAPS

`OVERLAPS(g1,g2)`

### ST_CONTAINS

`ST_CONTAINS(g1,g2)`

### ST_CROSSES

`ST_CROSSES(g1,g2)`

### ST_DIFFERENCE

`ST_DIFFERENCE(g1,g2)`

### ST_DISJOINT

`ST_DISJOINT(g1,g2)`

### ST_DISTANCE

`ST_DISTANCE(g1,g2)`

该示例返回 `1`。

示例 `SELECT ST_Distance(POINT(1,2),POINT(2,2))`

### ST_DISTANCE_SPHERE

`ST_DISTANCE_SPHERE(g1,g2[,r])`

两点以度表示经度、纬度，返回球面最短距离（米）；可选球半径 r 也以米为单位。
用 `Point(0,0)` 和 `Point(0,1)` 计算，默认半径下球面距离约 111195 米，ST_Distance 的平面距离为 1。
经纬度距离可在数据集 SQL 中算出数值列，再由计算字段绑定。

### ST_EQUALS

`ST_EQUALS(g1,g2)`

### ST_INTERSECTS

`ST_INTERSECTS(g1,g2)`

### ST_LENGTH

`ST_LENGTH(ls)`

### ST_OVERLAPS

`ST_OVERLAPS(g1,g2)`

### ST_TOUCHES

`ST_TOUCHES(g1,g2)`

### ST_WITHIN

`ST_WITHIN(g1,g2)`

### TOUCHES

`Touches(g1,g2)`

### WITHIN

`Within(g1,g2)`
