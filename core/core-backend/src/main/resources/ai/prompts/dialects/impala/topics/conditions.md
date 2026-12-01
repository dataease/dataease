# Impala 条件判断与空值

> 在 Apache Impala 4.5.0 构造条件分支、测试布尔值、填充空值或检查类型时读。

## IF

条件为真取第二参，为假或 NULL 取第三参。

`(BOOLEAN, BOOLEAN, BOOLEAN)` → `BOOLEAN`。`(BOOLEAN, TINYINT, TINYINT)` → `TINYINT`。`(BOOLEAN, SMALLINT, SMALLINT)` → `SMALLINT`。`(BOOLEAN, INT, INT)` → `INT`。`(BOOLEAN, BIGINT, BIGINT)` → `BIGINT`。`(BOOLEAN, FLOAT, FLOAT)` → `FLOAT`。`(BOOLEAN, DOUBLE, DOUBLE)` → `DOUBLE`。`(BOOLEAN, STRING, STRING)` → `STRING`。`(BOOLEAN, BINARY, BINARY)` → `BINARY`。`(BOOLEAN, TIMESTAMP, TIMESTAMP)` → `TIMESTAMP`。`(BOOLEAN, DECIMAL, DECIMAL)` → `DECIMAL`。`(BOOLEAN, DATE, DATE)` → `DATE`

示例 `IF(TRUE, 'yes', 'no')`

## ZEROIFNULL

数值 NULL 转为同类型的 0。

`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `ZEROIFNULL(CAST(NULL AS INT))`

## NULLIFZERO

数值 0 转为同类型 NULL，便于防止除零。

`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`。`(FLOAT)` → `FLOAT`。`(DOUBLE)` → `DOUBLE`。`(DECIMAL)` → `DECIMAL`

示例 `NULLIFZERO(0)`

## ISNULL / IFNULL / NVL

第一参非空取第一参，否则取第二参。

`(BOOLEAN, BOOLEAN)` → `BOOLEAN`。`(TINYINT, TINYINT)` → `TINYINT`。`(SMALLINT, SMALLINT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, BIGINT)` → `BIGINT`。`(FLOAT, FLOAT)` → `FLOAT`。`(DOUBLE, DOUBLE)` → `DOUBLE`。`(STRING, STRING)` → `STRING`。`(BINARY, BINARY)` → `BINARY`。`(TIMESTAMP, TIMESTAMP)` → `TIMESTAMP`。`(DECIMAL, DECIMAL)` → `DECIMAL`。`(DATE, DATE)` → `DATE`

示例 `ISNULL(CAST(NULL AS INT), 8)`

## COALESCE

返回首个非 NULL 值，实参须有兼容类型。

`(BOOLEAN, ...)` → `BOOLEAN`。`(TINYINT, ...)` → `TINYINT`。`(SMALLINT, ...)` → `SMALLINT`。`(INT, ...)` → `INT`。`(BIGINT, ...)` → `BIGINT`。`(FLOAT, ...)` → `FLOAT`。`(DOUBLE, ...)` → `DOUBLE`。`(STRING, ...)` → `STRING`。`(BINARY, ...)` → `BINARY`。`(TIMESTAMP, ...)` → `TIMESTAMP`。`(DECIMAL, ...)` → `DECIMAL`。`(DATE, ...)` → `DATE`

示例 `COALESCE(CAST(NULL AS INT), 8, 9)`

## ISTRUE

仅 TRUE 返回真。

`(BOOLEAN)` → `BOOLEAN`

示例 `ISTRUE(CAST(NULL AS BOOLEAN))`

## ISNOTTRUE

FALSE 或 NULL 返回真。

`(BOOLEAN)` → `BOOLEAN`

示例 `ISNOTTRUE(CAST(NULL AS BOOLEAN))`

## ISFALSE

仅 FALSE 返回真。

`(BOOLEAN)` → `BOOLEAN`

示例 `ISFALSE(CAST(NULL AS BOOLEAN))`

## ISNOTFALSE

TRUE 或 NULL 返回真。

`(BOOLEAN)` → `BOOLEAN`

示例 `ISNOTFALSE(CAST(NULL AS BOOLEAN))`

## NULLVALUE

判断实参是否为 NULL。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` → `BOOLEAN`

示例 `NULLVALUE(CAST(NULL AS STRING))`

## NONNULLVALUE

判断实参是否非 NULL。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` → `BOOLEAN`

示例 `NONNULLVALUE(42)`

## TYPEOF

返回输入表达式的类型名，保留十进制精度和小数位数。

`(BOOLEAN)` / `(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(CHAR)` / `(VARCHAR)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` / `(DATE)` / `(BINARY)` → `STRING`

示例 `TYPEOF(CAST(1 AS DECIMAL(6,2)))`

## DECODE

依次匹配搜索值，返回对应结果或默认值。NULL 可匹配 NULL。

`(x, key, value [, key, value ...] [, default])` → `compatible result type`

示例 `DECODE(2, 1, 'one', 2, 'two', 'other')`

## NULLIF

两参相等则返回 NULL，否则返回第一参。

`(T a, T b)` → `T`

示例 `NULLIF(2, 2)`

## NVL2

首参非空取第二参，为 NULL 取第三参。

`(test, T yes, T no)` → `T`

示例 `NVL2(CAST(NULL AS INT), 'present', 'absent')`
