# 查询表达式与运算符 · Data Type 至 Grouping element

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Data Type、Predefined Type、Digit、Expression、Factor、Grouping element。

## Data Type

`predefinedType | arrayType | rowType`

目标可为标量、行或数组，转换成功得到相应 SQL 类型。

示例 `CAST(ARRAY[2,3] AS INTEGER ARRAY)`。本例返回 `INTEGER ARRAY`，`[2, 3]`。

## Predefined Type

`characterType | characterVaryingType | characterLargeObjectType | binaryType | binaryVaryingType | binaryLargeObjectType | booleanType | smallintType | integerType | bigintType | numericType | realType | doublePrecisionType | decfloatType | dateType | timeType | timeWithTimeZoneType | timestampType | timestampWithTimeZoneType | intervalType | { tinyintType | javaObjectType | enumType | geometryType | jsonType | uuidType }`

选择内置数值、字符、二进制、日期、区间等类型。以目标类型约束值域。

示例 `CAST('7' AS INTEGER)`。本例返回 `INTEGER`，`7`。

## Digit

`0-9`

十进制数字 0 至 9 构成数值字面量，可用下划线分隔数字。

示例 `1_024`。本例返回 `INTEGER`，`1024`。

## Expression

`andCondition [ { OR andCondition } [...] ]`

AND 优先于 OR，用括号明确布尔表达式的逻辑层次。

示例 `TRUE OR FALSE AND FALSE`。本例返回 `BOOLEAN`，`TRUE`。

## Factor

`term [ { { * | / | { % } } term } [...] ]`

乘、除和取余在同一优先级，从左至右计算。

示例 `8 % 3 * 2`。本例返回 `INTEGER`，`4`。

## Grouping element

`expression | (expression [, ...]) | ()`

按表达式或元组分组。空分组产生整组汇总。

示例 `SELECT COUNT(*) FROM (VALUES (7),(7)) t(x) GROUP BY ()`。本例返回 `BIGINT`，`2`。
