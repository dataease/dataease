# Geometry Relations · CONTAINS 至 WITHIN

> 在 MariaDB 13.0.2 查 Geometry Relations 的参数、写法或返回结果时读。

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

`ST_DISTANCE_SPHERE(g1,g2,[r])`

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
