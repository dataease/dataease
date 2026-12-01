# 平面几何的运算符重载 · # 至 <>

> 按符号和左右操作数类型选择平面几何操作符时读。

核心二维平面几何按坐标单位度量，不表达地球经纬度距离。例如 `point(0,0) <-> point(4,3)` 为 5。

## #

- `# path → integer`　数顶点。
- `box # box → box`　求矩形交集。
- `# polygon → integer`　数顶点。
- `lseg # lseg → point`　求交点。
- `line # line → point`　求交点。

例如 `SELECT # path '[(0,0),(3,4)]'` 得到 `2`。

例如 `SELECT box '((3,3),(0,0))' # box '((4,4),(1,1))', lseg '[(0,0),(2,2)]' # lseg '[(0,2),(2,0)]'`。两矩形的交集为 (3,3),(1,1)，两线段的交点为 (1,1)。

## ##

- `point ## line → point`　取右对象上距左对象最近的点。
- `point ## lseg → point`　取右对象上距左对象最近的点。
- `point ## box → point`　取右对象上距左对象最近的点。
- `lseg ## box → point`　取右对象上距左对象最近的点。
- `line ## lseg → point`　取右对象上距左对象最近的点。
- `lseg ## lseg → point`　取右对象上距左对象最近的点。

例如 `SELECT point(4,3) ## line(point(0,0),point(4,3))` 得到 `(4,2.999999999999999)`。

## &&

- `polygon && polygon → boolean`　检查重叠。
- `box && box → boolean`　检查重叠。
- `circle && circle → boolean`　检查重叠。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' && polygon '((0,0),(0,2),(2,0))'` 得到 `t`。

## &<

- `polygon &< polygon → boolean`　重叠或位于左侧。
- `box &< box → boolean`　重叠或位于左侧。
- `circle &< circle → boolean`　重叠或位于左侧。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' &< polygon '((0,0),(0,2),(2,0))'` 得到 `t`。

## &<|

- `box &<| box → boolean`　重叠或位于下侧。
- `polygon &<| polygon → boolean`　重叠或位于下侧。
- `circle &<| circle → boolean`　重叠或位于下侧。

例如 `SELECT box(point(0,0),point(4,3)) &<| box(point(0,0),point(4,3))` 得到 `t`。

## &>

- `polygon &> polygon → boolean`　重叠或位于右侧。
- `box &> box → boolean`　重叠或位于右侧。
- `circle &> circle → boolean`　重叠或位于右侧。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' &> polygon '((0,0),(0,2),(2,0))'` 得到 `t`。

## *

- `point * point → point`　乘以点表示的复数，按坐标类型缩放或旋转。
- `path * point → path`　乘以点表示的复数，按坐标类型缩放或旋转。
- `box * point → box`　乘以点表示的复数，按坐标类型缩放或旋转。
- `circle * point → circle`　相乘。

例如 `SELECT point(4,3) * point(4,3)` 得到 `(7,24)`。

## +

- `point + point → point`　分别将坐标相加平移。
- `path + path → path`　顺序拼接。
- `path + point → path`　分别将坐标相加平移。
- `box + point → box`　分别将坐标相加平移。
- `circle + point → circle`　加法。

例如 `SELECT point(4,3) + point(4,3)` 得到 `(8,6)`。

例如 `SELECT npoints(path '[(0,0),(1,1)]' + path '[(2,2),(3,3)]')`。两条开放路径按顶点顺序连接，结果有 4 个点。

## -

- `point - point → point`　分别将坐标相减平移。
- `path - point → path`　分别将坐标相减平移。
- `box - point → box`　分别将坐标相减平移。
- `circle - point → circle`　求差。

例如 `SELECT point(4,3) - point(4,3)` 得到 `(0,0)`。

## /

- `point / point → point`　除以点表示的复数，按坐标类型缩放或旋转。
- `path / point → path`　除以点表示的复数，按坐标类型缩放或旋转。
- `box / point → box`　除以点表示的复数，按坐标类型缩放或旋转。
- `circle / point → circle`　相除。

例如 `SELECT point(4,3) / point(4,3)` 得到 `(1,0)`。

## <

- `box < box → boolean`　按面积比较，小于。
- `path < path → boolean`　小于。
- `circle < circle → boolean`　按面积比较，小于。
- `lseg < lseg → boolean`　按长度比较，小于。

例如 `SELECT box(point(0,0),point(4,3)) < box(point(0,0),point(4,3))` 得到 `f`。

## <->

- `point <-> point → float8`　两值间距离。
- `box <-> point → float8`　两值间距离。
- `point <-> line → float8`　两值间距离。
- `point <-> lseg → float8`　两值间距离。
- `point <-> box → float8`　两值间距离。
- `lseg <-> line → float8`　两值间距离。
- `lseg <-> box → float8`　两值间距离。
- `point <-> path → float8`　两值间距离。
- `box <-> box → float8`　两值间距离。
- `path <-> path → float8`　两值间距离。
- `line <-> line → float8`　两值间距离。
- `lseg <-> lseg → float8`　两值间距离。
- `polygon <-> polygon → float8`　两值间距离。
- `line <-> point → float8`　两值间距离。
- `lseg <-> point → float8`　两值间距离。
- `line <-> lseg → float8`　两值间距离。
- `box <-> lseg → float8`　两值间距离。
- `path <-> point → float8`　两值间距离。
- `polygon <-> circle → float8`　两值间距离。
- `circle <-> circle → float8`　两值间距离。
- `point <-> circle → float8`　两值间距离。
- `circle <-> polygon → float8`　两值间距离。
- `point <-> polygon → float8`　两值间距离。
- `polygon <-> point → float8`　两值间距离。
- `circle <-> point → float8`　两值间距离。

例如 `SELECT point(4,3) <-> point(4,3)` 得到 `0`。

## <<

- `polygon << polygon → boolean`　严格在左侧。
- `box << box → boolean`　严格在左侧。
- `point << point → boolean`　严格在左侧。
- `circle << circle → boolean`　严格在左侧。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' << polygon '((0,0),(0,2),(2,0))'` 得到 `f`。

## <<|

- `circle <<| circle → boolean`　严格在下方。
- `box <<| box → boolean`　严格在下方。
- `polygon <<| polygon → boolean`　严格在下方。
- `point <<| point → boolean`　严格在下方。

例如 `SELECT circle(point(0,0),3) <<| circle(point(0,0),3)` 得到 `f`。

## <=

- `box <= box → boolean`　按面积比较，小于等于。
- `path <= path → boolean`　小于等于。
- `circle <= circle → boolean`　按面积比较，小于等于。
- `lseg <= lseg → boolean`　按长度比较，小于等于。

例如 `SELECT box(point(0,0),point(4,3)) <= box(point(0,0),point(4,3))` 得到 `t`。

## <>

- `point <> point → boolean`　不相等。
- `circle <> circle → boolean`　按面积比较，不相等。
- `lseg <> lseg → boolean`　不相等。

例如 `SELECT point(4,3) <> point(4,3)` 得到 `f`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
