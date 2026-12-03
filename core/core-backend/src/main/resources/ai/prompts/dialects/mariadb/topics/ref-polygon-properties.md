# Polygon Properties · AREA 至 ST_NumInteriorRings

> 在 MariaDB 13.0.2 求多边形面积、质心、外环或孔的数量时读。

### AREA

与 `ST_AREA` 等价。参数写法 `AREA(poly)`。

### CENTROID

与 `ST_CENTROID` 等价。参数写法 `CENTROID(mpoly)`。

### ExteriorRing

与 `ST_ExteriorRing` 等价。参数写法 `ExteriorRing(poly)`。

### InteriorRingN

与 `ST_InteriorRingN` 等价。参数写法 `InteriorRingN(poly,N)`。

### NumInteriorRings

与 `ST_NumInteriorRings` 等价。参数写法 `NumInteriorRings(poly)`。

### ST_AREA

`ST_Area(poly) Area(poly)`

平面面积以坐标单位的平方表示，计算时扣除孔。例如边长为 4 的正方形内有一个边长为 1 的方孔，面积为 15。

### ST_CENTROID

`ST_Centroid(mpoly) Centroid(mpoly)`

### ST_ExteriorRing

`ST_ExteriorRing(poly) ExteriorRing(poly)`

### ST_InteriorRingN

`ST_InteriorRingN(poly,N) InteriorRingN(poly,N)`

### ST_NumInteriorRings

`ST_NumInteriorRings(poly) NumInteriorRings(poly)`
