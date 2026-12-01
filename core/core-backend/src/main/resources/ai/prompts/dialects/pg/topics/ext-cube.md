# cube · 多维点、包围盒与距离

> 目标库启用了 cube，需要多维点、包围盒与距离时读。

需要在本数据库启用 cube 1.5，并可解析扩展所在模式。cube 坐标使用 float8。<-> 求欧氏距离，<#> 用各维差绝对值之和，<=> 用最大单维差。-> 按维取坐标，~> 对区间端点排序。

例如 `SELECT cube(ARRAY[0,0]::float8[]) <-> cube(ARRAY[3,4]::float8[])`。结果为5。

## cube

单标量或单数组构造点，两标量构造一维区间，两数组给出两端点。首参为 cube 时在原有维度后追加一个坐标或一对区间边界。

- `cube(cube, float8) → cube`
- `cube(cube, float8, float8) → cube`
- `cube(float8) → cube`
- `cube(float8[]) → cube`
- `cube(float8, float8) → cube`
- `cube(float8[], float8[]) → cube`

例如 `SELECT cube(2::float8),cube(2::float8,4::float8),cube(ARRAY[1,2]::float8[],ARRAY[3,4]::float8[]),cube(cube(1::float8),2::float8,4::float8)`。一维点、一维区间、二维方盒及在点 1 上追加区间 [2,4] 得到的二维方盒。

## cube_dim

分别取维数或判断所有维度两端是否重合。

- `cube_dim(cube) → integer`

例如 `SELECT cube_dim(cube(ARRAY[2,4]::float8[]))`，得到 `2`。

## cube_distance

分别求欧氏、曼哈顿或切比雪夫距离。

- `cube_distance(cube, cube) → float8`

例如 `SELECT cube_distance(cube(ARRAY[2,4]::float8[]),cube(ARRAY[2,4]::float8[]))`，得到 `0`。

## cube_enlarge

分别按尺度扩大、取交集或取包住双方的最小方盒。

- `cube_enlarge(cube, float8, integer) → cube`

例如 `SELECT cube_enlarge(cube(ARRAY[2,4]::float8[]),2.5::float8,2)`，得到 `(-0.5, 1.5),(4.5, 6.5)`。

## cube_inter

分别按尺度扩大、取交集或取包住双方的最小方盒。

- `cube_inter(cube, cube) → cube`

例如 `SELECT cube_inter(cube(ARRAY[2,4]::float8[]),cube(ARRAY[2,4]::float8[]))`，得到 `(2, 4)`。

## cube_is_point

分别取维数或判断所有维度两端是否重合。

- `cube_is_point(cube) → boolean`

例如 `SELECT cube_is_point(cube(ARRAY[2,4]::float8[]))`，得到 `true`。

## cube_ll_coord

读取某一维的左下或右上端点坐标。

- `cube_ll_coord(cube, integer) → float8`

例如 `SELECT cube_ll_coord(cube(ARRAY[2,4]::float8[]),2)`，得到 `4`。

## cube_size

返回方盒体积。

- `cube_size(cube) → float8`

例如 `SELECT cube_size(cube(ARRAY[2,4]::float8[]))`，得到 `0`。

## cube_subset

按一组维度编号投影子空间。

- `cube_subset(cube, integer[]) → cube`

例如 `SELECT cube_subset(cube(ARRAY[2,4]::float8[]),ARRAY[2])`，得到 `(4)`。

## cube_union

分别按尺度扩大、取交集或取包住双方的最小方盒。

- `cube_union(cube, cube) → cube`

例如 `SELECT cube_union(cube(ARRAY[2,4]::float8[]),cube(ARRAY[2,4]::float8[]))`，得到 `(2, 4)`。

## cube_ur_coord

读取某一维的左下或右上端点坐标。

- `cube_ur_coord(cube, integer) → float8`

例如 `SELECT cube_ur_coord(cube(ARRAY[2,4]::float8[]),2)`，得到 `4`。

## distance_chebyshev

分别求欧氏、曼哈顿或切比雪夫距离。

- `distance_chebyshev(cube, cube) → float8`

例如 `SELECT distance_chebyshev(cube(ARRAY[2,4]::float8[]),cube(ARRAY[2,4]::float8[]))`，得到 `0`。

## distance_taxicab

分别求欧氏、曼哈顿或切比雪夫距离。

- `distance_taxicab(cube, cube) → float8`

例如 `SELECT distance_taxicab(cube(ARRAY[2,4]::float8[]),cube(ARRAY[2,4]::float8[]))`，得到 `0`。

## &&

- `cube && cube → boolean`　重叠。

例如 `SELECT cube(ARRAY[2,4]::float8[]) && cube(ARRAY[2,4]::float8[])` 得到 `t`。

## ->

- `cube -> integer → float8`　读指定坐标。

例如 `SELECT cube(ARRAY[2,4]::float8[]) -> 2` 得到 `4`。

## <

- `cube < cube → boolean`　小于。

例如 `SELECT cube(ARRAY[2,4]::float8[]) < cube(ARRAY[2,4]::float8[])` 得到 `f`。

## <#>

- `cube <#> cube → float8`　曼哈顿距离。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <#> cube(ARRAY[2,4]::float8[])` 得到 `0`。

## <->

- `cube <-> cube → float8`　欧氏距离。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <-> cube(ARRAY[2,4]::float8[])` 得到 `0`。

## <=

- `cube <= cube → boolean`　小于等于。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <= cube(ARRAY[2,4]::float8[])` 得到 `t`。

## <=>

- `cube <=> cube → float8`　切比雪夫距离。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <=> cube(ARRAY[2,4]::float8[])` 得到 `0`。

## <>

- `cube <> cube → boolean`　不相等。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <> cube(ARRAY[2,4]::float8[])` 得到 `f`。

## <@

- `cube <@ cube → boolean`　被右值包含。

例如 `SELECT cube(ARRAY[2,4]::float8[]) <@ cube(ARRAY[2,4]::float8[])` 得到 `t`。

## =

- `cube = cube → boolean`　相等。

例如 `SELECT cube(ARRAY[2,4]::float8[]) = cube(ARRAY[2,4]::float8[])` 得到 `t`。

## >

- `cube > cube → boolean`　大于。

例如 `SELECT cube(ARRAY[2,4]::float8[]) > cube(ARRAY[2,4]::float8[])` 得到 `f`。

## >=

- `cube >= cube → boolean`　大于等于。

例如 `SELECT cube(ARRAY[2,4]::float8[]) >= cube(ARRAY[2,4]::float8[])` 得到 `t`。

## @>

- `cube @> cube → boolean`　包含右值。

例如 `SELECT cube(ARRAY[2,4]::float8[]) @> cube(ARRAY[2,4]::float8[])` 得到 `t`。

## ~>

- `cube ~> integer → float8`　取排序所用端点坐标。

例如 `SELECT cube(ARRAY[2,4]::float8[]) ~> 2` 得到 `2`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/cube.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/cube)
