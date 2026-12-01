# 平面几何 · area 至 slope

> 计算平面几何的位置、度量或转换时读。

核心二维平面几何按坐标单位度量，不表达地球经纬度距离。例如 `point(0,0) <-> point(4,3)` 为 5。

## area

求几何面积。对开放路径无法定义。

- `area(geometric_type) → double precision`

目录重载（参数 → 返回）

- `area(box) → float8`
- `area(circle) → float8`
- `area(path) → float8`

例如 `area(box(point(0,0),point(4,3)))`。该样例得到 `12`。

## bound_box

合并两个 box 的最小外包矩形。

- `bound_box(box, box) → box`

目录重载（参数 → 返回）

- `bound_box(box, box) → box`

例如 `bound_box(box(point(0,0),point(1,2)),box(point(2,2),point(4,5)))`。该样例得到 `(4,5),(0,0)`。

## box

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `box(circle) → box`
- `box(point) → box`
- `box(point, point) → box`
- `box(polygon) → box`

目录重载（参数 → 返回）

- `box(circle) → box`
- `box(point) → box`
- `box(point, point) → box`
- `box(polygon) → box`

例如 `box(point(0,0),point(4,3))`。该样例得到 `(4,3),(0,0)`。

## center

求中心点。

- `center(geometric_type) → point`

目录重载（参数 → 返回）

- `center(box) → point`
- `center(circle) → point`

例如 `center(box(point(0,0),point(4,2)))`。该样例得到 `(2,1)`。

## circle

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `circle(box) → circle`
- `circle(point, double precision) → circle`
- `circle(polygon) → circle`

目录重载（参数 → 返回）

- `circle(box) → circle`
- `circle(point, float8) → circle`
- `circle(polygon) → circle`

例如 `circle(point(2,3),4)`。

## diagonal

取矩形一条对角线的线段。

- `diagonal(box) → lseg`

目录重载（参数 → 返回）

- `diagonal(box) → lseg`

例如 `diagonal(box(point(0,0),point(4,3)))`。该样例得到 `[(4,3),(0,0)]`。

## diameter

diameter / radius，分别返回圆的直径和半径。

- `diameter(circle) → double precision`

目录重载（参数 → 返回）

- `diameter(circle) → float8`

例如 `diameter(circle(point(2,3),4))`。该样例得到 `8`。

## height

取矩形纵向、横向的跨度。

- `height(box) → double precision`

目录重载（参数 → 返回）

- `height(box) → float8`

例如 `height(box(point(0,0),point(4,3)))`。该样例得到 `3`。

## isclosed

判断路径是否闭合或开放。

- `isclosed(path) → boolean`

目录重载（参数 → 返回）

- `isclosed(path) → boolean`

例如 `isclosed(path '[(0,0),(4,3)]')`。该样例得到 `f`。

## isopen

判断路径是否闭合或开放。

- `isopen(path) → boolean`

目录重载（参数 → 返回）

- `isopen(path) → boolean`

例如 `isopen(path '[(0,0),(4,3)]')`。该样例得到 `t`。

## length

返回路径总长度或线段长度。

- `length(geometric_type) → double precision`

目录重载（参数 → 返回）

- `length(lseg) → float8`
- `length(path) → float8`

例如 `length(lseg(point(0,0),point(4,3)))`。该样例得到 `5`。

## line

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `line(point, point) → line`

目录重载（参数 → 返回）

- `line(point, point) → line`

例如 `line(point(0,0),point(4,3))`。该样例得到 `{0.75,-1,0}`。

## lseg

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `lseg(box) → lseg`
- `lseg(point, point) → lseg`

目录重载（参数 → 返回）

- `lseg(box) → lseg`
- `lseg(point, point) → lseg`

例如 `lseg(point(0,0),point(4,3))`。该样例得到 `[(0,0),(4,3)]`。

## npoints

计路径或多边形的顶点数。

- `npoints(geometric_type) → integer`

目录重载（参数 → 返回）

- `npoints(path) → integer`
- `npoints(polygon) → integer`

例如 `npoints(path '[(0,0),(4,3)]')`。该样例得到 `2`。

## path

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `path(polygon) → path`

目录重载（参数 → 返回）

- `path(polygon) → path`

例如 `path(polygon '((0,0),(0,2),(2,0))')`。该样例得到 `((0,0),(0,2),(2,0))`。

## pclose

将路径转为闭合或开放路径。

- `pclose(path) → path`

目录重载（参数 → 返回）

- `pclose(path) → path`

例如 `pclose(path '[(0,0),(4,3)]')`。该样例得到 `((0,0),(4,3))`。

## point

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `point(double precision, double precision) → point`
- `point(box) → point`
- `point(circle) → point`
- `point(lseg) → point`
- `point(polygon) → point`

目录重载（参数 → 返回）

- `point(box) → point`
- `point(circle) → point`
- `point(float8, float8) → point`
- `point(lseg) → point`
- `point(polygon) → point`

例如 `point(4,3)`。该样例得到 `(4,3)`。

## polygon

用坐标或兼容几何对象构造目标类型。嵌套构造可指定端点、外包矩形或半径。

- `polygon(box) → polygon`
- `polygon(circle) → polygon`
- `polygon(integer, circle) → polygon`
- `polygon(path) → polygon`

目录重载（参数 → 返回）

- `polygon(box) → polygon`
- `polygon(circle) → polygon`
- `polygon(integer, circle) → polygon`
- `polygon(path) → polygon`

例如 `polygon(box(point(0,0),point(4,3)))`。该样例得到 `((0,0),(0,3),(4,3),(4,0))`。

## popen

将路径转为闭合或开放路径。

- `popen(path) → path`

目录重载（参数 → 返回）

- `popen(path) → path`

例如 `popen(path '[(0,0),(4,3)]')`。该样例得到 `[(0,0),(4,3)]`。

## radius

diameter / radius，分别返回圆的直径和半径。

- `radius(circle) → double precision`

目录重载（参数 → 返回）

- `radius(circle) → float8`

例如 `radius(circle(point(2,3),4))`。该样例得到 `4`。

## slope

求两点连线斜率。

- `slope(point, point) → double precision`

目录重载（参数 → 返回）

- `slope(point, point) → float8`

例如 `slope(point(0,0),point(4,3))`。该样例得到 `0.75`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-geometry.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
