# JSON 创建、校验、标量取值和数组展开

> 创建 JSON 对象或数组、检查路径存在、读取嵌套值或展开行集。

```sql
SELECT JSON_VALUE(N'{"n":8}', '$.n') AS n_text,
       JSON_PATH_EXISTS(N'{"n":null}', '$.n') AS has_n
```

返回字符 8 和整数 1。路径存在与路径值非 NULL 是两种判断。

## ISJSON

`ISJSON ( expression [, json_type_constraint] )`

返回 1 或 0，NULL 输入返回 NULL。2022 可指定 VALUE、ARRAY、OBJECT、SCALAR。 示例 `ISJSON(N'[7,9]', ARRAY)`。

## JSON_ARRAY

`JSON_ARRAY([value [, ...]] [NULL ON NULL | ABSENT ON NULL])`

2022 构造 JSON 文本，默认数组忽略 NULL，对象保留 NULL。ABSENT ON NULL / NULL ON NULL 可显式选择。 示例 `JSON_ARRAY(7,9)`。

## JSON_MODIFY

`JSON_MODIFY ( expression , path , newValue )`

在输入 JSON 字符串的路径修改或追加单值，返回新的 JSON 字符串。 示例 `JSON_MODIFY(N'{"qty":7}', '$.qty', 9)`。

## JSON_OBJECT

`JSON_OBJECT([key : value [, ...]] [NULL ON NULL | ABSENT ON NULL])`

2022 构造 JSON 文本，默认数组忽略 NULL，对象保留 NULL。ABSENT ON NULL / NULL ON NULL 可显式选择。 示例 `JSON_OBJECT('qty':7)`。

## JSON_PATH_EXISTS

`JSON_PATH_EXISTS( value_expression , sql_json_path )`

2022 检查路径存在，返回 int 1、0 或 NULL。不取值。 示例 `JSON_PATH_EXISTS(N'{"qty":7}', '$.qty')`。

## JSON_QUERY

`JSON_QUERY(expression [, path])`

JSON_QUERY 返回对象/数组文本 nvarchar(max)，JSON_VALUE 返回标量 nvarchar(4000)。使用 lax 或 strict 控制错误处理。 示例 `JSON_QUERY(N'{"qty":[7]}', '$.qty')`。

## JSON_VALUE

`JSON_VALUE ( expression , path )`

JSON_QUERY 返回对象/数组文本 nvarchar(max)，JSON_VALUE 返回标量 nvarchar(4000)。使用 lax 或 strict 控制错误处理。 示例 `JSON_VALUE(N'{"qty":7}', '$.qty')`。

## OPENJSON

`OPENJSON( jsonExpression [ , path ] ) [ <with_clause> ] <with_clause> ::= WITH ( { colName type [ column_path ] [ AS JSON ] } [ ,...n ] )`

兼容级别 130 起将数组或对象变为表。可传路径并通过 WITH 声明列和类型。
