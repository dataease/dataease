# JSON 与 XML（JSON_OBJECT 至 JSON_TYPE）

> 构造或提取 JSON、遍历路径、处理 XML 表达式；JSON_OBJECT、JSON_OBJECTAGG、JSON_PRETTY、JSON_QUERY、JSON_REMOVE、JSON_REPLACE、JSON_SET、JSON_STORAGE_SIZE、JSON_TYPE时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## JSON_OBJECT

由表达式构造 JSON 数组或键值对象；核对空值子句。

形式：`JSON_OBJECT( jsonKeyVal [, jsonKeyVal]* [nullBehavior] )`。

实测 `JSON_OBJECT(KEY 'a' VALUE 2)` → `{"a":2}`（VARCHAR）。

## JSON_OBJECTAGG

SQL 使用 JSON_OBJECTAGG。NULL ON NULL 保留空值键，ABSENT ON NULL 忽略该成员。

形式：`JSON_OBJECTAGG( [KEY] key VALUE value [NULL ON NULL | ABSENT ON NULL] )`。

实测 `SELECT JSON_OBJECTAGG(KEY 'v' VALUE x) FROM (VALUES(1),(3)) AS t(x)` →
`{"v":3}`（VARCHAR）。

## JSON_PRETTY

将 JSON 文本格式化便于阅读。

形式：`JSON_PRETTY(jsonValue)`。

实测 `JSON_PRETTY('{"a":2}')` → `{   "a" : 2 }`（VARCHAR）。

## JSON_QUERY

选择对象或数组，返回 JSON 文本。WITH CONDITIONAL ARRAY WRAPPER 只在需要时包装，WITH UNCONDITIONAL
ARRAY WRAPPER 总是包装。

形式：`JSON_QUERY(jsonValue, path [{ WITHOUT [ARRAY] | WITH [CONDITIONAL |
UNCONDITIONAL] [ARRAY] } WRAPPER] [{ ERROR | NULL | EMPTY ARRAY | EMPTY
OBJECT } ON EMPTY] [{ ERROR | NULL | EMPTY ARRAY | EMPTY OBJECT } ON ERROR] )`。

实测 `JSON_QUERY('{"a":2}','lax $')` → `{"a":2}`（VARCHAR）。

## JSON_REMOVE

返回移除指定 JSON 路径后的文档。

形式：`JSON_REMOVE(jsonValue, path [, path])`。

实测 `JSON_REMOVE('{"a":2}','$.a')` → `{}`（VARCHAR）。

## JSON_REPLACE

仅替换已存在的路径，返回 JSON 文本。

形式：`JSON_REPLACE(jsonValue, path, val [, path, val]*)`。

实测 `JSON_REPLACE('{"a":2}','$.a',3)` → `{"a":3}`（VARCHAR）。

## JSON_SET

按路径和值的成对参数设置成员；路径存在时替换，不存在时新建。

形式：`JSON_SET(jsonValue, path, val [, path, val]*)`。

实测 `JSON_SET('{"a":2}','$.a',3)` → `{"a":3}`（VARCHAR）。

## JSON_STORAGE_SIZE

取 JSON 序列化/存储尺寸估计。

形式：`JSON_STORAGE_SIZE(jsonValue)`。

实测 `JSON_STORAGE_SIZE('{"a":2}')` → `7`（INTEGER）。

## JSON_TYPE

识别 JSON 值的类型。

形式：`JSON_TYPE(jsonValue)`。

实测 `JSON_TYPE('{"a":2}')` → `OBJECT`（VARCHAR）。
