# JSON 与 XML（EXISTSNODE 至 JSON_LENGTH）

> 构造或提取 JSON、遍历路径、处理 XML 表达式；EXISTSNODE、EXTRACTVALUE、JSON_ARRAY、JSON_ARRAYAGG、JSON_DEPTH、JSON_EXISTS、JSON_INSERT、JSON_KEYS、JSON_LENGTH时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## EXISTSNODE

测试 XPath 路径是否选择到 XML 节点，存在返回 1，否则返回 0。

形式：`EXISTSNODE(xml, xpath, [, namespaces])`。

实测 `EXISTSNODE('<a>2</a>','/a')` → `1`（INTEGER）。

## EXTRACTVALUE

按 XPath 取 XML 中节点的文本，返回字符串。

形式：`EXTRACTVALUE(xml, xpathExpr))`。

实测 `EXTRACTVALUE('<a>2</a>','/a')` → `2`（VARCHAR）。

## JSON_ARRAY

由表达式构造 JSON 数组或键值对象；核对空值子句。

形式：`JSON_ARRAY( [jsonVal [, jsonVal]*] [nullBehavior] )`。

实测 `JSON_ARRAY(2,NULL NULL ON NULL)` → `[2,null]`（VARCHAR）。

## JSON_ARRAYAGG

SQL 使用 JSON_ARRAYAGG。ABSENT ON NULL 忽略 SQL 空值，NULL ON NULL 写入 JSON null。

形式：`JSON_ARRAYAGG( value [ORDER BY orderItem [, orderItem]*] [NULL ON NULL |
ABSENT ON NULL] )`。

实测 `SELECT JSON_ARRAYAGG(x) FROM (VALUES(1),(3)) AS t(x)` → `[1,3]`（VARCHAR）。

## JSON_DEPTH

求 JSON 嵌套深度。

形式：`JSON_DEPTH(jsonValue)`。

实测 `JSON_DEPTH('{"a":2}')` → `2`（INTEGER）。

## JSON_EXISTS

路径有命中则返回布尔值；ON ERROR 控制错误时的布尔值、UNKNOWN 或异常。

形式：
`JSON_EXISTS(jsonValue, path [{ TRUE | FALSE | UNKNOWN | ERROR } ON ERROR] )`。

实测 `JSON_EXISTS('{"a":2}','lax $.a')` → `true`（BOOLEAN）。

## JSON_INSERT

仅添加原文档中不存在的路径，返回 JSON 文本。

形式：`JSON_INSERT(jsonValue, path, val [, path, val]*)`。

实测 `JSON_INSERT('{"a":2}','$.b',3)` → `{"a":2,"b":"3"}`（VARCHAR）。

## JSON_KEYS

返回 JSON 对象的键集合。

形式：`JSON_KEYS(jsonValue [, path])`。

实测 `JSON_KEYS('{"a":2}')` → `["a"]`（VARCHAR）。

## JSON_LENGTH

返回指定路径处 JSON 值的成员数。

形式：`JSON_LENGTH(jsonValue [, path])`。

实测 `JSON_LENGTH('{"a":2}')` → `1`（INTEGER）。
