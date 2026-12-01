# 查询表达式与运算符 · Compare 至 Null Predicate Right Hand Side

> 区别空值与三值逻辑、比较集合中全部或任一成员时读。Compare、Condition、Condition Right Hand Side、Comparison Right Hand Side、Quantified Comparison Right Hand Side、Null Predicate Right Hand Side。

## Compare

`<> | <= | >= | = | < | > | { != } | &&`

相等、不等、大于、小于及含等号的比较返回三值布尔结果。&& 比较几何包围盒是否相交。

示例 `2 <> 3`。本例返回 `BOOLEAN`，`TRUE`。

## Condition

`operand [ conditionRightHandSide ] | NOT condition | EXISTS ( query ) | UNIQUE [ nullsDistinct ] ( query ) | INTERSECTS (operand, operand)`

EXISTS 测试子查询是否有行，NOT 取反。UNIQUE 检查子查询重复行，可指定空值处理。INTERSECTS 比较几何包围盒。

示例 `EXISTS (SELECT 1 WHERE FALSE)`。本例返回 `BOOLEAN`，`FALSE`。

## Condition Right Hand Side

`comparisonRightHandSide | quantifiedComparisonRightHandSide | nullPredicateRightHandSide | distinctPredicateRightHandSide | quantifiedDistinctPredicateRightHandSide | booleanTestRightHandSide | typePredicateRightHandSide | jsonPredicateRightHandSide | betweenPredicateRightHandSide | inPredicateRightHandSide | likePredicateRightHandSide | regexpPredicateRightHandSide`

在左操作数后选择比较、范围、集合、模式或类型测试，WHERE 仅保留 TRUE。

示例 `2 IN (1,2,3)`。本例返回 `BOOLEAN`，`TRUE`。

## Comparison Right Hand Side

`compare operand`

比较兼容类型的两个值，任一为 NULL 时普通比较得到 UNKNOWN。

示例 `3 >= 2`。本例返回 `BOOLEAN`，`TRUE`。

## Quantified Comparison Right Hand Side

`compare { ALL | ANY | SOME } ( { query | { array } } )`

ALL 要求每项成立，ANY 和 SOME 至少一项成立，空集上 ALL 为真、ANY 为假。

示例 `3 > ALL(SELECT X FROM SYSTEM_RANGE(1,2))`。本例返回 `BOOLEAN`，`TRUE`。

## Null Predicate Right Hand Side

`IS [ NOT ] NULL`

显式判空返回布尔值，可用 IS NOT NULL 判断存在值。

示例 `CAST(NULL AS INTEGER) IS NULL`。本例返回 `BOOLEAN`，`TRUE`。
