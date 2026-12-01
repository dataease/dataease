# GaussDB 几何计算

> 平面图形的中心、面积、长度或半径时读。

例如 `radius(circle '((0,0),3)')` 取半径 3。

### area

- `area(object)` → double precision。计算可求面积的平面几何对象的面积。

### center

- `center(object)` → point。输出几何对象的中心点。

### diameter

- `diameter(circle)` → double precision。计算圆的直径或半径。

### height

- `height(box)` → double precision。读取几何对象沿相应坐标轴的跨度。

### isclosed

- `isclosed(path)` → Boolean。测试路径是否闭合或开放。

### isopen

- `isopen(path)` → Boolean。测试路径是否闭合或开放。

### length

- `length(object)` → double precision。

### npoints

- `npoints(path)` → int。返回路径或多边形含有的点数。
- `npoints(polygon)` → int。返回路径或多边形含有的点数。

### pclose

- `pclose(path)` → path。转换路径的闭合状态，返回新路径。

### popen

- `popen(path)` → path。转换路径的闭合状态，返回新路径。

### radius

- `radius(circle)` → double precision。计算圆的直径或半径。

### width

- `width(box)` → double precision。读取几何对象沿相应坐标轴的跨度。

[华为云 GaussDB 集中式 V2.0-8.x · 几何函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2023.html)
