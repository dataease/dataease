# 平面几何的运算符重载 · <@ 至 ~=

> 按符号和左右操作数类型选择平面几何操作符时读。

核心二维平面几何按坐标单位度量，不表达地球经纬度距离。例如 `point(0,0) <-> point(4,3)` 为 5。

## <@

- `polygon <@ polygon → boolean`　被右操作数包含。
- `box <@ box → boolean`　被右操作数包含。
- `point <@ box → boolean`　点在矩形中。
- `point <@ path → boolean`　点在闭合路径内或开放路径上。
- `point <@ polygon → boolean`　被右操作数包含。
- `point <@ circle → boolean`　被右操作数包含。
- `circle <@ circle → boolean`　被右操作数包含。
- `point <@ line → boolean`　点是否在线上。
- `point <@ lseg → boolean`　被右操作数包含。
- `lseg <@ line → boolean`　线段是否在线上。
- `lseg <@ box → boolean`　被右操作数包含。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' <@ polygon '((0,0),(0,2),(2,0))'` 得到 `t`。

## <^

- `point <^ point → boolean`　历史别名，优先使用 <<|。
- `box <^ box → boolean`　位于下方，边界可接触。

例如 `SELECT point(4,3) <^ point(4,3)` 得到 `f`。

## =

- `box = box → boolean`　按面积比较，相等。
- `path = path → boolean`　相等。
- `circle = circle → boolean`　按面积比较，相等。
- `lseg = lseg → boolean`　相等。
- `line = line → boolean`　相等。

例如 `SELECT box(point(0,0),point(4,3)) = box(point(0,0),point(4,3))` 得到 `t`。

## >

- `box > box → boolean`　按面积比较，大于。
- `path > path → boolean`　大于。
- `circle > circle → boolean`　按面积比较，大于。
- `lseg > lseg → boolean`　按长度比较，大于。

例如 `SELECT box(point(0,0),point(4,3)) > box(point(0,0),point(4,3))` 得到 `f`。

## >=

- `box >= box → boolean`　按面积比较，大于等于。
- `path >= path → boolean`　大于等于。
- `circle >= circle → boolean`　按面积比较，大于等于。
- `lseg >= lseg → boolean`　按长度比较，大于等于。

例如 `SELECT box(point(0,0),point(4,3)) >= box(point(0,0),point(4,3))` 得到 `t`。

## >>

- `polygon >> polygon → boolean`　严格在右侧。
- `box >> box → boolean`　严格在右侧。
- `point >> point → boolean`　严格在右侧。
- `circle >> circle → boolean`　严格在右侧。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' >> polygon '((0,0),(0,2),(2,0))'` 得到 `f`。

## >^

- `point >^ point → boolean`　历史别名，优先使用 |>>。
- `box >^ box → boolean`　位于上方，边界可接触。

例如 `SELECT point(4,3) >^ point(4,3)` 得到 `f`。

## ?#

- `path ?# path → boolean`　相交。
- `box ?# box → boolean`　历史别名，优先使用 &&。
- `lseg ?# lseg → boolean`　相交。
- `lseg ?# line → boolean`　相交。
- `lseg ?# box → boolean`　相交。
- `line ?# box → boolean`　相交。
- `line ?# line → boolean`　相交。

例如 `SELECT path '[(0,0),(3,4)]' ?# path '[(0,0),(3,4)]'` 得到 `f`。

## ?-

- `point ?- point → boolean`　同一水平线。
- `?- lseg → boolean`　是否水平。
- `?- line → boolean`　是否水平。

例如 `SELECT point(4,3) ?- point(4,3)` 得到 `t`。

## ?-|

- `lseg ?-| lseg → boolean`　是否垂直。
- `line ?-| line → boolean`　是否垂直。

例如 `SELECT lseg(point(0,0),point(4,3)) ?-| lseg(point(0,0),point(4,3))` 得到 `f`。

## ?|

- `point ?| point → boolean`　同一竖直线。
- `?| lseg → boolean`　是否竖直。
- `?| line → boolean`　是否竖直。

例如 `SELECT point(4,3) ?| point(4,3)` 得到 `t`。

## ?||

- `lseg ?|| lseg → boolean`　是否平行。
- `line ?|| line → boolean`　是否平行。

例如 `SELECT lseg(point(0,0),point(4,3)) ?|| lseg(point(0,0),point(4,3))` 得到 `t`。

## @-@

- `@-@ path → float8`　各路径段长度之和。
- `@-@ lseg → float8`　两端点间距离。

例如 `SELECT @-@ path '[(0,0),(3,4)]'` 得到 `5`。

## @>

- `box @> point → boolean`　包含右操作数。
- `polygon @> polygon → boolean`　包含右操作数。
- `box @> box → boolean`　包含右操作数。
- `path @> point → boolean`　包含右操作数。
- `polygon @> point → boolean`　包含右操作数。
- `circle @> point → boolean`　包含右操作数。
- `circle @> circle → boolean`　包含右操作数。

例如 `SELECT box(point(0,0),point(4,3)) @> point(4,3)` 得到 `t`。

## @@

- `@@ box → point`　取中心。
- `@@ lseg → point`　取中心。
- `@@ polygon → point`　取中心。
- `@@ circle → point`　取中心。

例如 `SELECT @@ box(point(0,0),point(4,3))` 得到 `(2,1.5)`。

## |&>

- `box |&> box → boolean`　重叠或位于上侧。
- `polygon |&> polygon → boolean`　重叠或位于上侧。
- `circle |&> circle → boolean`　重叠或位于上侧。

例如 `SELECT box(point(0,0),point(4,3)) |&> box(point(0,0),point(4,3))` 得到 `t`。

## |>>

- `circle |>> circle → boolean`　严格在上方。
- `box |>> box → boolean`　严格在上方。
- `polygon |>> polygon → boolean`　严格在上方。
- `point |>> point → boolean`　严格在上方。

例如 `SELECT circle(point(0,0),3) |>> circle(point(0,0),3)` 得到 `f`。

## ~=

- `polygon ~= polygon → boolean`　几何上相同。
- `box ~= box → boolean`　几何上相同。
- `point ~= point → boolean`　几何上相同。
- `circle ~= circle → boolean`　几何上相同。

例如 `SELECT polygon '((0,0),(0,2),(2,0))' ~= polygon '((0,0),(0,2),(2,0))'` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
