# JSON 路径、XML 方法和行集展开

> 拆 JSON 数组、处理 JSON null、提取 XML、绑定 XQuery 或把查询输出成 JSON/XML 时读。

2022 将 JSON 存成 nvarchar。JSON_VALUE 取标量，输出 nvarchar(4000)，lax 模式遇到复合值或过长值返回 NULL，strict 模式报错。JSON_QUERY 取数组或对象。JSON_MODIFY 返回修改后的字符串。不写入表。路径用 $.key、$[n] 和双引号转义属性名。OPENJSON 需要兼容级别 130。默认列为 key、value、type，WITH 显式定义类型和路径，AS JSON 保留子文档。

    SELECT j.qty FROM OPENJSON(N'[{"qty":4},{"qty":7}]')
      WITH (qty int '$.qty') AS j

返回整数 4、7。FOR JSON PATH 用列别名构造层级。AUTO 按表产生层级。按需要加 ROOT、INCLUDE_NULL_VALUES、WITHOUT_ARRAY_WRAPPER。FOR XML 可选 RAW、AUTO、EXPLICIT、PATH，TYPE 输出 xml。ELEMENTS XSINIL 可保留空值。
XML 列上的 .nodes(path) 把匹配节点转为行，.value('(path)[1]','int') 要求至多一项，.exist(path) 返回 1、0 或 NULL，.query(path) 返回 XML 片段。WITH XMLNAMESPACES 声明前缀或默认命名空间。sql:column() 和 sql:variable() 引入关系值。

    SELECT n.x.value('(@qty)[1]','int') AS qty
    FROM (SELECT CAST('<r><i qty="7"/></r>' AS xml) AS doc) AS d
    CROSS APPLY d.doc.nodes('/r/i') AS n(x)

返回 7。XML_SCHEMA_NAMESPACE 返回指定已注册 XML Schema Collection 的架构。

FOR XML 的 XMLSCHEMA 可附加内联 XSD 架构。
