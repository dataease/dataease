# Calcite 行、数组、映射与多重集操作符

> 用方括号构造集合、取第几个元素、查键、测试集合成员或保留重复次数时读。

- `ROW(2,3)`、`(2,3)`　按位置构造两个字段的行。实测 `ROW(2,3)[1]` 返回 INTEGER 2。具名字段的行可按字段名或点号访问。
- `ARRAY[2,3]`　构造同一公共元素类型的有序数组。`a[n]` 以 1 为首个位置。BigQuery 库还提供 `a[OFFSET(n)]` 从
  0 起、`a[ORDINAL(n)]` 从 1 起，SAFE_OFFSET / SAFE_ORDINAL 的越界结果为 NULL。实测
  `ARRAY[2,3][OFFSET(0)]` 返回 2。
- `MAP['a',2,'b',3]`　交替传键和值，映射有统一键类型和值类型。`m['a']` 取得 INTEGER 2，缺失键返回 NULL。
- `MULTISET[1,1,2]`　无序、可重复的集合。`CARDINALITY` 返回 3。集合非空且仅有一个元素时 `ELEMENT` 返回该元素，
  空集合返回 NULL，多于一个元素会失败。
- `ARRAY(SELECT x FROM t)`、`MULTISET(SELECT x FROM t)`　由子查询列构造集合。MAP(query)
  要求恰有键、值两列；本宿主常量两列样本校验为 MAP，实际查询计划未能执行。

`v MEMBER OF m` 测元素是否存在。`m IS [NOT] A SET` 判断有无重复，`m IS [NOT] EMPTY` 判断有无元素。
`a [NOT] SUBMULTISET OF b` 按每个元素出现次数判断包含。上述谓词返回 BOOLEAN。

`m1 MULTISET UNION [ALL | DISTINCT] m2` 合并，INTERSECT 取交集，EXCEPT 取差集，省略修饰词时保留重复。
ALL 的三个操作分别对元素计数求和、取最小值、相减到零为止。实测
`CARDINALITY(MULTISET[1,2] MULTISET UNION ALL MULTISET[2])` 返回 3。

用 `SELECT n FROM UNNEST(ARRAY[2,3]) AS t(n) ORDER BY n` 可把数组展开为两行 2 和 3；WITH
ORDINALITY 增加从 1 开始的位置列。需要数组作为单值时保留 ARRAY，不要展开为行。

来源为
[Calcite 1.35.0 集合和构造器](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#value-constructors)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
