# LineString Properties · ENDPOINT 至 ST_STARTPOINT

> 在 MariaDB 13.0.2 求折线长度、取首尾点、第几个顶点或统计顶点数时读。

### ENDPOINT

与 `ST_ENDPOINT` 等价。参数写法 `ENDPOINT(ls)`。

### GLENGTH

`GLength(ls)`

### NumPoints

与 `ST_NumPoints` 等价。参数写法 `NumPoints(ls)`。

### PointN

与 `ST_PointN` 等价。参数写法 `PointN(ls,N)`。

### STARTPOINT

与 `ST_STARTPOINT` 等价。参数写法 `STARTPOINT(ls)`。

### ST_ENDPOINT

`ST_EndPoint(ls) EndPoint(ls)`

### ST_NUMPOINTS

`ST_NumPoints(ls) NumPoints(ls)`

### ST_POINTN

`ST_PointN(ls,N) PointN(ls,N)`

序号从 1 起。对 `LineString(Point(0,0),Point(3,4))` 取第 2 点为 POINT(3 4)，
第 4 点为 NULL，平面线长为 5。

### ST_STARTPOINT

`ST_StartPoint(ls) StartPoint(ls)`
