# 聚合与有序集合 · every 至 jsonb_object_agg_unique_strict

> 汇总分组、统计分布或计算假设排名时读。

常规聚合在每组计算一次。FILTER 决定参与行，聚合内 ORDER BY 决定输入顺序。WITHIN GROUP 包含排序表达式。聚合可用的列与整组行有关。

PostgreSQL 16 起提供本篇的 SQL/JSON 聚合 `JSON_ARRAYAGG`、`JSON_OBJECTAGG`，
以及 JSON/JSONB 聚合中名称含 `_strict` 或 `_unique` 的函数。
版本较早或未知时，按需要的结果和空值策略选用已支持的普通聚合。以下替代写法适用于 9.6 至 15。

保留空值的数组用 `json_agg(v ORDER BY id)`。
需要跳过空值且保留零行与全 NULL 的区别时，用以下表达式。

```sql
CASE WHEN count(*) = 0 THEN NULL
     ELSE COALESCE(json_agg(v ORDER BY id) FILTER (WHERE v IS NOT NULL),
                   '[]'::json)
END
```

零行得到 SQL NULL，全 NULL 的非空输入得到空数组。
需要 jsonb 时将聚合和空数组类型一起改为 jsonb。

普通对象聚合用 `json_object_agg(k,v)` 或 `jsonb_object_agg(k,v)`，键不能为空。
需要拒绝重复键时，须先按组检查键转成文本后的唯一性，连值为 NULL 的条目也要检查。仅在键约束、空值策略和返回类型均满足需求时选用旧版写法。

## every

bool_and / every / bool_or，布尔聚合忽略 NULL，前两者检查所有非空值为真，bool_or 检查至少一个为真。

- `every(boolean) → boolean`

目录重载（参数 → 返回）

- `every(boolean) → boolean`

例如 `SELECT every(v>10) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `f`。

## grouping

分组选项的位掩码。实参与 GROUP BY 表达式一致，最右位是最低位。

- `GROUPING(group_by_expression(s)) → integer`

例如，以下查询按总计、明细的顺序输出。

```sql
SELECT grouping(v)
FROM (VALUES (10),(20)) AS t(v)
GROUP BY ROLLUP(v)
ORDER BY grouping(v) DESC, v
```

总计行返回 1，两个明细组分别返回 0。

## json_agg

聚合为数组，保留空值。

- `json_agg(anyelement ORDER BY input_sort_columns) → json`

目录重载（参数 → 返回）

- `json_agg(anyelement) → json`

例如 `SELECT json_agg(v ORDER BY v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `[2, 4]`。

## json_agg_strict

聚合为数组，跳过空值。

- `json_agg_strict(anyelement) → json`

目录重载（参数 → 返回）

- `json_agg_strict(anyelement) → json`

例如 `SELECT json_agg_strict(v ORDER BY v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `[2, 4]`。

## json_arrayagg

SQL/JSON 聚合，可控制空值、返回类型。对象还可要求键唯一。

- `json_arrayagg([ value_expression ] [ ORDER BY sort_expression ] [ { NULL | ABSENT } ON NULL ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`

例如 `SELECT json_arrayagg(v ORDER BY v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `[2, 4]`。

## json_object_agg

聚合为键值对象，键不能为空，保留空值。

- `json_object_agg(key "any", value "any" ORDER BY input_sort_columns) → json`

目录重载（参数 → 返回）

- `json_object_agg(key "any", value "any") → json`

例如 `SELECT json_object_agg(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{ "2" : 2, "4" : 4 }`。

## json_object_agg_strict

聚合为键值对象，键不能为空，跳过空值。

- `json_object_agg_strict(key "any", value "any") → json`

目录重载（参数 → 返回）

- `json_object_agg_strict(key "any", value "any") → json`

例如 `SELECT json_object_agg_strict(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{ "2" : 2, "4" : 4 }`。

## json_object_agg_unique

聚合为键值对象，键不能为空，保留空值，键重复时报错。

- `json_object_agg_unique(key "any", value "any") → json`

目录重载（参数 → 返回）

- `json_object_agg_unique(key "any", value "any") → json`

例如 `SELECT json_object_agg_unique(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{ "2" : 2, "4" : 4 }`。

## json_object_agg_unique_strict

聚合为键值对象，键不能为空，跳过空值，键重复时报错。

- `json_object_agg_unique_strict(key "any", value "any") → json`

目录重载（参数 → 返回）

- `json_object_agg_unique_strict(key "any", value "any") → json`

例如 `SELECT json_object_agg_unique_strict(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{ "2" : 2, "4" : 4 }`。

## json_objectagg

SQL/JSON 聚合，可控制空值、返回类型。对象还可要求键唯一。

- `json_objectagg([ { key_expression { VALUE | ':' } value_expression } ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE [ KEYS ] ] [ RETURNING data_type [ FORMAT JSON [ ENCODING UTF8 ] ] ])`

例如 `SELECT json_objectagg((v::text) : v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{ "2" : 2, "4" : 4 }`。

## jsonb_agg

聚合为数组，保留空值。

- `jsonb_agg(anyelement ORDER BY input_sort_columns) → jsonb`

目录重载（参数 → 返回）

- `jsonb_agg(anyelement) → jsonb`

例如 `SELECT jsonb_agg(v ORDER BY v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `[2, 4]`。

## jsonb_agg_strict

聚合为数组，跳过空值。

- `jsonb_agg_strict(anyelement) → jsonb`

目录重载（参数 → 返回）

- `jsonb_agg_strict(anyelement) → jsonb`

例如 `SELECT jsonb_agg_strict(v ORDER BY v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `[2, 4]`。

## jsonb_object_agg

聚合为键值对象，键不能为空，保留空值。

- `jsonb_object_agg(key "any", value "any" ORDER BY input_sort_columns) → jsonb`

目录重载（参数 → 返回）

- `jsonb_object_agg(key "any", value "any") → jsonb`

例如 `SELECT jsonb_object_agg(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{"2": 2, "4": 4}`。

## jsonb_object_agg_strict

聚合为键值对象，键不能为空，跳过空值。

- `jsonb_object_agg_strict(key "any", value "any") → jsonb`

目录重载（参数 → 返回）

- `jsonb_object_agg_strict(key "any", value "any") → jsonb`

例如 `SELECT jsonb_object_agg_strict(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{"2": 2, "4": 4}`。

## jsonb_object_agg_unique

聚合为键值对象，键不能为空，保留空值，键重复时报错。

- `jsonb_object_agg_unique(key "any", value "any") → jsonb`

目录重载（参数 → 返回）

- `jsonb_object_agg_unique(key "any", value "any") → jsonb`

例如 `SELECT jsonb_object_agg_unique(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{"2": 2, "4": 4}`。

## jsonb_object_agg_unique_strict

聚合为键值对象，键不能为空，跳过空值，键重复时报错。

- `jsonb_object_agg_unique_strict(key "any", value "any") → jsonb`

目录重载（参数 → 返回）

- `jsonb_object_agg_unique_strict(key "any", value "any") → jsonb`

例如 `SELECT jsonb_object_agg_unique_strict(v::text,v) FROM (VALUES (2),(4)) AS t(v)`。该样例得到 `{"2": 2, "4": 4}`。
