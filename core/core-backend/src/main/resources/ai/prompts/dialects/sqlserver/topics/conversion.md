# 类型转换、条件分支、校验与空值替换

> 转换失败返回空值、处理多分支、判断数值、挑最大/最小或替换空白。

```sql
SELECT TRY_CONVERT(int,N'bad') AS bad_integer,
       ISNULL(CAST(NULL AS varchar(2)), 'abcd') AS truncated,
       GREATEST(3,NULL,5) AS max_value
```

应得 NULL、ab、5。ISNULL 替换值按首参数长度发生截断。

## CAST / CONVERT

`CAST ( expression AS data_type [ ( length ) ] )`

`CONVERT ( data_type [ ( length ) ] , expression [ , style ] )`

CAST/CONVERT 正常转换，TRY 系列在解析失败时返回 NULL。显式禁止的转换仍报错。CONVERT 的 style 用于日期和二进制格式。

## COMPRESS

`COMPRESS ( expression )`

COMPRESS 用 Gzip 生成 varbinary(max)。DECOMPRESS 返回 varbinary(max)，读取文本时转换回原编码类型。 示例 `COMPRESS(N'order-12')`。

## DECOMPRESS

`DECOMPRESS ( expression )`

COMPRESS 用 Gzip 生成 varbinary(max)。DECOMPRESS 返回 varbinary(max)，读取文本时转换回原编码类型。 示例 `DECOMPRESS(COMPRESS(N'order-12'))`。

## ISNULL

`ISNULL ( check_expression , replacement_value )`

判断 SQL NULL 或返回空引用。另用 STIsEmpty 判断空形状。 返回类型 int。 示例 `ISNULL(CAST(NULL AS int), 7)`。

## ISNUMERIC

`ISNUMERIC ( expression )`

能转换为任一数值类型时返回 1。校验目标 int 可直接 TRY_CONVERT(int,x)。 示例 `ISNUMERIC(N'2.50')`。

## CHOOSE

`CHOOSE ( index , val_1 , val_2 [ , val_n ] )`

从 1 开始的索引选取列表值，越界返回 NULL，输出按类型优先级归并。 示例 `CHOOSE(2, N'north', N'south')`。

## GREATEST

`GREATEST ( expression1 [ , ...expressionN ] )`

2022 起比较 1 到 254 个可转换到共同类型的值，忽略 NULL，全为 NULL 时返回 NULL。 示例 `GREATEST(3, NULL, 7)`。

## IIF

`IIF( boolean_expression, true_value, false_value )`

条件为 TRUE 取第二参数，FALSE 或 UNKNOWN 取第三参数，按 CASE 的优先级返回结果。 示例 `IIF(7 > 3, N'yes', N'no')`。

## LEAST

`LEAST ( expression1 [ , ...expressionN ] )`

2022 起比较 1 到 254 个可转换到共同类型的值，忽略 NULL，全为 NULL 时返回 NULL。 示例 `LEAST(3, NULL, 7)`。

## PARSE

`PARSE ( string_value AS data_type [ USING culture ] )`

在空间实例与其文本表示之间转换。

## SQL_VARIANT_PROPERTY

`SQL_VARIANT_PROPERTY ( expression , property )`

按 property 取 sql_variant 的 BaseType、Precision、Scale、MaxLength 等元信息。 示例 `SQL_VARIANT_PROPERTY(CAST(2 AS sql_variant), 'BaseType')`。

## TRY_CAST

`TRY_CAST ( expression AS data_type [ ( length ) ] )`

CAST/CONVERT 正常转换，TRY 系列在解析失败时返回 NULL。显式禁止的转换仍报错。CONVERT 的 style 用于日期和二进制格式。

## TRY_CONVERT

`TRY_CONVERT ( data_type [ ( length ) ] , expression [ , style ] )`

CAST/CONVERT 正常转换，TRY 系列在解析失败时返回 NULL。显式禁止的转换仍报错。CONVERT 的 style 用于日期和二进制格式。

## TRY_PARSE

`TRY_PARSE ( string_value AS data_type [ USING culture ] )`

通过 CLR 按可选 culture 解析数值或日期时间。TRY_PARSE 对不可解析值返回 NULL。
