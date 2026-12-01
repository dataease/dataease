# seg · 带有效位信息的区间

> 目标库启用了 seg，需要带有效位信息的区间时读。

需要在本数据库启用 seg 1.4，并可解析扩展所在模式。seg 可表示端点或区间。包含和重叠操作使用区间上下界，适用于近似测量。

例如 `SELECT '2 .. 8'::seg @> '4'::seg`。结果为true。

## seg_center

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_center(seg) → real`

例如 `SELECT seg_center('2 .. 8'::seg)`，得到 `5`。

## seg_inter

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_inter(seg, seg) → seg`

例如 `SELECT seg_inter('2 .. 8'::seg,'2 .. 8'::seg)`，得到 `2 .. 8`。

## seg_lower

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_lower(seg) → real`

例如 `SELECT seg_lower('2 .. 8'::seg)`，得到 `2`。

## seg_size

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_size(seg) → real`

例如 `SELECT seg_size('2 .. 8'::seg)`，得到 `6`。

## seg_union

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_union(seg, seg) → seg`

例如 `SELECT seg_union('2 .. 8'::seg,'2 .. 8'::seg)`，得到 `2 .. 8`。

## seg_upper

分别取中点、下界、上界、跨度或计算两段的交、包络区间。

- `seg_upper(seg) → real`

例如 `SELECT seg_upper('2 .. 8'::seg)`，得到 `8`。

## &&

- `seg && seg → boolean`　重叠。

例如 `SELECT '2 .. 8'::seg && '2 .. 8'::seg` 得到 `t`。

## &<

- `seg &< seg → boolean`　重叠或在左侧。

例如 `SELECT '2 .. 8'::seg &< '2 .. 8'::seg` 得到 `t`。

## &>

- `seg &> seg → boolean`　重叠或在右侧。

例如 `SELECT '2 .. 8'::seg &> '2 .. 8'::seg` 得到 `t`。

## <

- `seg < seg → boolean`　小于。

例如 `SELECT '2 .. 8'::seg < '2 .. 8'::seg` 得到 `f`。

## <<

- `seg << seg → boolean`　在左侧。

例如 `SELECT '2 .. 8'::seg << '2 .. 8'::seg` 得到 `f`。

## <=

- `seg <= seg → boolean`　小于等于。

例如 `SELECT '2 .. 8'::seg <= '2 .. 8'::seg` 得到 `t`。

## <>

- `seg <> seg → boolean`　不相等。

例如 `SELECT '2 .. 8'::seg <> '2 .. 8'::seg` 得到 `f`。

## <@

- `seg <@ seg → boolean`　被右值包含。

例如 `SELECT '2 .. 8'::seg <@ '2 .. 8'::seg` 得到 `t`。

## =

- `seg = seg → boolean`　相等。

例如 `SELECT '2 .. 8'::seg = '2 .. 8'::seg` 得到 `t`。

## >

- `seg > seg → boolean`　大于。

例如 `SELECT '2 .. 8'::seg > '2 .. 8'::seg` 得到 `f`。

## >=

- `seg >= seg → boolean`　大于等于。

例如 `SELECT '2 .. 8'::seg >= '2 .. 8'::seg` 得到 `t`。

## >>

- `seg >> seg → boolean`　在右侧。

例如 `SELECT '2 .. 8'::seg >> '2 .. 8'::seg` 得到 `f`。

## @>

- `seg @> seg → boolean`　包含右值。

例如 `SELECT '2 .. 8'::seg @> '2 .. 8'::seg` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/seg.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/seg)
