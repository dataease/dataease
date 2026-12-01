# 平面几何 · width 至 运算符与谓词

> 计算平面几何的位置、度量或转换时读。

核心二维平面几何按坐标单位度量，不表达地球经纬度距离。例如 `point(0,0) <-> point(4,3)` 为 5。

## width

取矩形纵向、横向的跨度。

- `width(box) → double precision`

目录重载（参数 → 返回）

- `width(box) → float8`

例如 `width(box(point(0,0),point(4,3)))`。该样例得到 `4`。

## 运算符与谓词

- `geometric_type + point → geometric_type`
- `path + path → path`
- `geometric_type - point → geometric_type`
- `geometric_type * point → geometric_type`
- `geometric_type / point → geometric_type`
- `@-@ geometric_type → double precision`
- `@@ geometric_type → point`
- `# geometric_type → integer`
- `geometric_type # geometric_type → point`
- `box # box → box`
- `geometric_type ## geometric_type → point`
- `geometric_type <-> geometric_type → double precision`
- `geometric_type @> geometric_type → boolean`
- `geometric_type <@ geometric_type → boolean`
- `geometric_type && geometric_type → boolean`
- `geometric_type << geometric_type → boolean`
- `geometric_type >> geometric_type → boolean`
- `geometric_type &< geometric_type → boolean`
- `geometric_type &> geometric_type → boolean`
- `geometric_type <<| geometric_type → boolean`
- `geometric_type |>> geometric_type → boolean`
- `geometric_type &<| geometric_type → boolean`
- `geometric_type |&> geometric_type → boolean`
- `box <^ box → boolean`
- `box >^ box → boolean`
- `geometric_type ?# geometric_type → boolean`
- `?- line → boolean`
- `?- lseg → boolean`
- `point ?- point → boolean`
- `?| line → boolean`
- `?| lseg → boolean`
- `point ?| point → boolean`
- `line ?-| line → boolean`
- `lseg ?-| lseg → boolean`
- `line ?|| line → boolean`
- `lseg ?|| lseg → boolean`
- `geometric_type ~= geometric_type → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-geometry.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
