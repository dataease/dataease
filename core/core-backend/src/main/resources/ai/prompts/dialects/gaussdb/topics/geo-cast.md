# GaussDB 几何类型转换

> 在点、圆、矩形、多边形间转换时读。

例如 `box(point(0,0),point(2,3))` 由两个对角顶点创建矩形。

### box

- `box(circle)` → box。
- `box(point, point)` → box。
- `box(polygon)` → box。

### circle

- `circle(box)` → circle。
- `circle(point, double precision)` → circle。
- `circle(polygon)` → circle。

### lseg

- `lseg(box)` → lseg。
- `lseg(point, point)` → lseg。

### path

- `path(polygon)` → path。

### point

- `point(double precision, double precision)` → point。
- `point(box)` → point。
- `point(circle)` → point。
- `point(lseg)` → point。
- `point(polygon)` → point。

### polygon

- `polygon(box)` → polygon。
- `polygon(circle)` → polygon。
- `polygon(npts, circle)` → polygon。
- `polygon(path)` → polygon。

### slope

- `slope(point, point)` → double。

[华为云 GaussDB 集中式 V2.0-8.x · 几何类型转换函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2024.html)
