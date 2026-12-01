# JSON 与 XML（JSON_VALUE 至 XMLTRANSFORM）

> 构造或提取 JSON、遍历路径、处理 XML 表达式，或查询 JSON_VALUE、XMLTRANSFORM 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## JSON_VALUE

取路径处的标量，默认字符结果，可用 RETURNING 指定 SQL 类型；ON EMPTY 处理未命中，ON ERROR 处理错误。

形式：`JSON_VALUE(jsonValue, path [RETURNING type] [{ ERROR | NULL | DEFAULT
expr } ON EMPTY] [{ ERROR | NULL | DEFAULT expr } ON ERROR] )`。

实测 `JSON_VALUE('{"a":2}','lax $.a' RETURNING INTEGER)` → `2`（INTEGER）。

## XMLTRANSFORM

用输入的 XSLT 样式表转换 XML，返回变换后的字符串。

形式：`XMLTRANSFORM(xml, xslt)`。

实测以文本节点为输入，XSLT 的 text 输出模板取节点值，返回 VARCHAR `2`。例式
`XMLTRANSFORM('<a>2</a>', xslt_text)` 的第二个参数是完整样式表。
