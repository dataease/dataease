# 查询表达式与运算符 · Distinct Predicate Right Hand Side 至 Between Predicate Right Hand Side

> 进行空安全比较、类型与 JSON 测试或区间筛选时读。Distinct Predicate Right Hand Side、Quantified Distinct Predicate Right Hand Side、Boolean Test Right Hand Side、Type Predicate Right Hand Side、JSON Predicate Right Hand Side、Between Predicate Right Hand Side。

## Distinct Predicate Right Hand Side

`IS [ NOT ] [ DISTINCT FROM ] operand`

空安全相等时，两边同为 NULL 也相等。IS DISTINCT FROM 对结果取反。

示例 `NULL IS NOT DISTINCT FROM NULL`。本例返回 `BOOLEAN`，`TRUE`。

## Quantified Distinct Predicate Right Hand Side

`IS [ NOT ] [ DISTINCT FROM ] { ALL | ANY | SOME } ( { query | array } )`

对集合成员逐一进行空安全比较，用 ANY 或 ALL 合并。

示例 `NULL IS NOT DISTINCT FROM ANY(ARRAY[1,NULL])`。本例返回 `BOOLEAN`，`TRUE`。

## Boolean Test Right Hand Side

`IS [ NOT ] { TRUE | FALSE | UNKNOWN }`

使用 IS TRUE、IS FALSE、IS UNKNOWN 测试三值状态，输出确定的布尔值。

示例 `(NULL = 1) IS UNKNOWN`。本例返回 `BOOLEAN`，`TRUE`。

## Type Predicate Right Hand Side

`IS [ NOT ] OF (dataType [,...])`

测试表达式是否属于所列类型之一。

示例 `1 IS OF (INTEGER,BIGINT)`。本例返回 `BOOLEAN`，`TRUE`。

## JSON Predicate Right Hand Side

`IS [ NOT ] JSON [ VALUE | ARRAY | OBJECT | SCALAR ] [ [ WITH | WITHOUT ] UNIQUE [ KEYS ] ]`

验证能否解析为 JSON，可限定对象、数组、标量及键唯一性。

示例 `'{"a":1}' IS JSON OBJECT WITH UNIQUE KEYS`。本例返回 `BOOLEAN`，`TRUE`。

## Between Predicate Right Hand Side

`[ NOT ] BETWEEN [ ASYMMETRIC | SYMMETRIC ] operand AND operand`

普通 BETWEEN 包含两端。SYMMETRIC 允许上下界互换。

示例 `5 BETWEEN SYMMETRIC 8 AND 3`。本例返回 `BOOLEAN`，`TRUE`。
