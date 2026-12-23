# XML 与 JSON · XMLTABLE 至 XPATH_EXISTS

> 在 KingbaseES V8 查 XML 与 JSON 的参数、写法或返回结果时读。

### XMLTABLE

{{shared:pg/xmltable}}

### XML_IS_WELL_FORMED

`xml_is_well_formed(text)`

示例 `SELECT xml_is_well_formed('<abc/>')`

### XML_IS_WELL_FORMED_CONTENT

`xml_is_well_formed_content(text)`

### XML_IS_WELL_FORMED_DOCUMENT

`xml_is_well_formed_document(text)`

### XPATH

{{shared:pg/xpath}}

V009R001C010 的 PG 模式用 pg_typeof 显示 xml[]，SQL Server 模式显示 xml{}。

### XPATH_EXISTS

`xpath_exists(xpath, xml [, nsarray])`
