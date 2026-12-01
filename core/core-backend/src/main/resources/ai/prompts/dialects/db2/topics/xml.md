# XML 构造、XQuery 检索与关系投影

> 要构造 XML 节点或属性、序列化 XML、判断节点存在、验证 XML Schema 或把 XPath/XQuery 结果展开为明细行时读。

命名元素、属性等的 SQL 标识符按 Db2 的大小写规则解析。小写 XML 名称用双引号保留大小写。以下 doc 为 XML 列，涉及验证与转换的场景需要已有的模式或样式表。

### XMLPARSE

`XMLPARSE(DOCUMENT text [PRESERVE WHITESPACE])`。解析 XML 文档字符串，返回 XML 类型。例如 `XMLPARSE(DOCUMENT '<a>7</a>')`。

### XMLTEXT

`XMLTEXT(s)`。构造 XML 文本节点，序列化时需要的特殊字符由引擎转义。例如 `XMLTEXT('A&B')`。

### XMLCOMMENT

`XMLCOMMENT(s)`。创建 XML 注释节点。例如 `XMLCOMMENT('subtotal')`。

### XMLPI

`XMLPI(NAME target [, s])`。生成 XML 处理指令节点。例如 `XMLPI(NAME "report",'summary')`。

### XMLELEMENT

`XMLELEMENT(NAME tag [, content ...])`。生成单个元素，可同时带名称空间与属性。例如 `XMLELEMENT(NAME "qty",amount)`。

### XMLATTRIBUTES

`XMLATTRIBUTES(value AS attr [, ...])`。在 XMLELEMENT 内创建属性，空值按 XML 构造规则处理。例如 `XMLELEMENT(NAME "item",XMLATTRIBUTES(order_id AS "id"))`。

### XMLNAMESPACES

`XMLNAMESPACES(uri AS prefix [, ...])`。为 XML 构造或 XMLTABLE 的路径声明名称空间。例如 `XMLELEMENT(NAME "p:item",XMLNAMESPACES('urn:orders' AS "p"),amount)`。

### XMLFOREST

`XMLFOREST(value AS tag [, ...])`。构造由多个元素组成的 XML 序列。例如 `XMLFOREST(amount AS "amount",region AS "region")`。

### XMLROW

`XMLROW(value AS tag [, ...])`。从一条关系行构造带顶层元素的 XML 文档。例如 `XMLROW(order_id AS "id",amount AS "amount")`。

### XMLCONCAT

`XMLCONCAT(xml, xml [, ...])`。拼接非空 XML 参数为 XML 序列。例如 `XMLCONCAT(XMLELEMENT(NAME "a",1),XMLELEMENT(NAME "b",2))`。

### XMLDOCUMENT

`XMLDOCUMENT(xml)`。创建 XML 文档节点；内容须能构成合法文档。例如 `XMLDOCUMENT(XMLELEMENT(NAME "item",amount))`。

### XMLQUERY

`XMLQUERY(xquery PASSING doc AS variable)`。执行 XQuery 并返回 XML 序列。例如 `XMLQUERY('$v/order/item' PASSING doc AS "v")`。

### XMLSERIALIZE

`XMLSERIALIZE(CONTENT xml AS type)`。将 XML 内容序列化为指定字符或二进制 SQL 类型。例如 `XMLSERIALIZE(CONTENT doc AS CLOB(1M))`。

### XMLVALIDATE

`XMLVALIDATE(DOCUMENT xml ACCORDING TO XMLSCHEMA ID schema_name)`。对已有注册的 XML Schema 验证并返回含验证信息的 XML。例如 `XMLVALIDATE(DOCUMENT doc ACCORDING TO XMLSCHEMA ID app.orders_schema)`。

### XMLXSROBJECTID

`XMLXSROBJECTID(xml)`。返回用于校验该 XML 文档的模式对象 BIGINT 标识。例如 `XMLXSROBJECTID(doc)`。

### XSLTRANSFORM

`XSLTRANSFORM(xml USING stylesheet [WITH parameters] [AS type])`。使用已知 XSL 样式表转换文档，指定目标 SQL 类型。例如 `XSLTRANSFORM(doc USING stylesheet AS CLOB(1M))`。

### REC2XML

`REC2XML(version, format, row_tag, col [, ...])`。按所选格式把列名与列值转换为带 XML 标签的字符串。例如 `REC2XML(1.0,'COLATTVAL','order',order_id,amount)`。

### XMLAGG

`XMLAGG(xml ORDER BY sort_key)`。将组内非空 XML 值聚集为有序 XML 序列。例如 `XMLAGG(XMLELEMENT(NAME "order",amount) ORDER BY order_id)`。

### XMLGROUP

`XMLGROUP(value AS name [, ...] ORDER BY sort_key)`。将一组关系行转换成具有一个根元素的 XML 文档。例如 `XMLGROUP(amount AS "amount" ORDER BY order_id)`。

### XMLEXISTS

`XMLEXISTS(xquery PASSING doc AS variable)`。谓词检查 XQuery 结果序列是否非空。例如 `WHERE XMLEXISTS('$v/order/id' PASSING doc AS "v")`。

### XMLTABLE

`XMLTABLE(row_xquery PASSING doc COLUMNS name type PATH item_path)`。每个行路径匹配项生成一行，列 PATH 针对当前项求值。例如 `SELECT x.qty FROM orders o, XMLTABLE('$d/order/item' PASSING o.doc AS "d" COLUMNS qty INTEGER PATH 'qty') AS x`。
