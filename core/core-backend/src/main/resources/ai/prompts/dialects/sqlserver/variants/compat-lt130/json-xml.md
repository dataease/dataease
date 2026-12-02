# SQL Server 兼容级别低于 130 的 XML 展开与 JSON 限制

> 拆 JSON 数组、判断 OPENJSON 的可用性、用 XML 的 nodes() 和 value() 展开已有 XML 列时读。

OPENJSON 需要当前库兼容级别至少 130。处理 JSON 数组时，优先查看是否有可读取的关系明细表。已有 XML 类型列时，在支持 XML 数据类型的 SQL Server 上，可以用 nodes() 展开节点，再用 value() 取标量值。下面返回整数 7。

```sql
SELECT n.x.value('(@qty)[1]', 'int') AS qty
FROM (SELECT CAST('<r><i qty="7"/></r>' AS xml) AS doc) AS d
CROSS APPLY d.doc.nodes('/r/i') AS n(x)
```

XML 的 exist() 测试是否有匹配节点，query() 返回 XML 片段。WITH XMLNAMESPACES 声明前缀或默认命名空间，sql:column() 和 sql:variable() 将关系值或变量引入 XQuery。XML_SCHEMA_NAMESPACE 返回已注册的 XML Schema Collection 架构。

FOR XML 支持 RAW、AUTO、EXPLICIT、PATH。TYPE 返回 xml；ELEMENTS XSINIL 为 NULL 值保留元素；XMLSCHEMA 可附加内联 XSD。需要稳定的 XML 结构时明确元素与属性名。

SQL Server 2016 起可单独使用 JSON_VALUE 取标量、JSON_QUERY 取数组或对象、JSON_MODIFY 返回修改后的文本，以及 FOR JSON PATH 或 AUTO 生成 JSON。这些用法按服务端版本判断。JSON_VALUE 在 lax 模式遇到复合值或超过其 4000 字符上限的标量时返回 NULL，strict 模式报错。FOR JSON 可以指定 ROOT、INCLUDE_NULL_VALUES、WITHOUT_ARRAY_WRAPPER。
