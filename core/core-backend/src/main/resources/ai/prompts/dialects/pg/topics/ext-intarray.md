# intarray · 整数集合与带条件数组检索

> 目标库启用了 intarray，需要整数集合与带条件数组检索时读。

需要在本数据库启用 intarray 1.5，并可解析扩展所在模式。仅针对不含 NULL 的 integer[]。支持交集、并集、删除、排序及 query_int 查询。uniq 相邻去重，配合 sort 可全局去重。

17.12 的 querytree(query_int) 已停止实现，调用会报错。布尔匹配使用 @@ 和 ~~。

例如 `SELECT uniq(sort(ARRAY[4,2,4]))`。结果为{2,4}。

## icount

分别统计元素、找首个下标或根据单个整数构建整数集合。

- `icount(integer[]) → integer`

例如 `SELECT icount(ARRAY[2])`，得到 `1`。

## idx

分别统计元素、找首个下标或根据单个整数构建整数集合。

- `idx(integer[], integer) → integer`

例如 `SELECT idx(ARRAY[2],2)`，得到 `1`。

## intset

分别统计元素、找首个下标或根据单个整数构建整数集合。

- `intset(integer) → integer[]`

例如 `SELECT intset(2)`，得到 `{2}`。

## sort

排序、按下标范围取子数组或删除相邻重复值，sort 的方向由参数确定。

- `sort(integer[]) → integer[]`
- `sort(integer[], text) → integer[]`

例如 `SELECT sort(ARRAY[3,1,2]),sort(ARRAY[3,1,2],'desc')`。{1,2,3} 与 {3,2,1}。

## sort_asc

排序、按下标范围取子数组或删除相邻重复值，sort 的方向由参数确定。

- `sort_asc(integer[]) → integer[]`

例如 `SELECT sort_asc(ARRAY[3,1,2])`。{1,2,3}。

## sort_desc

排序、按下标范围取子数组或删除相邻重复值，sort 的方向由参数确定。

- `sort_desc(integer[]) → integer[]`

例如 `SELECT sort_desc(ARRAY[3,1,2])`。{3,2,1}。

## subarray

排序、按下标范围取子数组或删除相邻重复值，sort 的方向由参数确定。

- `subarray(integer[], integer) → integer[]`
- `subarray(integer[], integer, integer) → integer[]`

例如 `SELECT subarray(ARRAY[4,6,8],2),subarray(ARRAY[4,6,8],2,1)`。{6,8} 与 {6}。起点从 1 计，第三参是长度。

## uniq

排序、按下标范围取子数组或删除相邻重复值，sort 的方向由参数确定。

- `uniq(integer[]) → integer[]`

例如 `SELECT uniq(ARRAY[1,1,2,1])`。{1,2,1}，仅相邻重复会被删除。

## #

- `# integer[] → integer`　元素计数或寻找下标。
- `integer[] # integer → integer`　元素计数或寻找下标。

例如 `SELECT # ARRAY[4,6,8],ARRAY[4,6,8] # 6`。(3,2)，一元形式数元素，二元形式找下标。

## &

- `integer[] & integer[] → integer[]`　整数集合交集。

例如 `SELECT ARRAY[2,4] & ARRAY[2,4]` 得到 `{2,4}`。

## &&

- `integer[] && integer[] → boolean`　重叠。

例如 `SELECT ARRAY[2,4] && ARRAY[2,4]` 得到 `t`。

## +

- `integer[] + integer → integer[]`　追加元素或数组。
- `integer[] + integer[] → integer[]`　追加元素或数组。

例如 `SELECT ARRAY[2,4]+2,ARRAY[2,4]+ARRAY[4,6]`。返回 {2,4,2} 与 {2,4,4,6}，右侧整数追加一个元素，右侧数组按顺序拼接，均保留重复值。

## -

- `integer[] - integer → integer[]`　移除元素或求集合差集。
- `integer[] - integer[] → integer[]`　移除元素或求集合差集。

例如 `SELECT ARRAY[2,4] - 2` 得到 `{4}`。

## <@

- `integer[] <@ integer[] → boolean`　被右值包含。

例如 `SELECT ARRAY[2,4] <@ ARRAY[2,4]` 得到 `t`。

## @>

- `integer[] @> integer[] → boolean`　包含右值。

例如 `SELECT ARRAY[2,4] @> ARRAY[2,4]` 得到 `t`。

## @@

- `integer[] @@ query_int → boolean`　数组匹配 query_int。

例如 `SELECT ARRAY[2,4] @@ '2 & 4'::query_int` 得到 `t`。

## |

- `integer[] | integer → integer[]`　整数集合并集。
- `integer[] | integer[] → integer[]`　整数集合并集。

例如 `SELECT ARRAY[2,4] | 2` 得到 `{2,4}`。

## ~~

- `query_int ~~ integer[] → boolean`　query_int 匹配数组。

例如 `SELECT '2 & 4'::query_int ~~ ARRAY[2,4]` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/intarray.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/intarray)
