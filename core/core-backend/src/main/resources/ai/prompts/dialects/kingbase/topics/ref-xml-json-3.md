# XML 与 JSON · XMLTABLE 至 XPATH_EXISTS

> 在 KingbaseES V8 查 XML 与 JSON 的参数、写法或返回结果时读。

### XMLTABLE

`XMLTABLE([XML_namespaces_clause,] XQuery_string XMLTABLE_option)`

`XMLNAMESPACES({[string AS identifier|DEFAULT sting]}[,...])`

`[XML_passing_clause][RETURNING SEQUENCE BY REF][COLUMN XML_table_column [,...]]`

`PASSING [BY VALUE] (expr [ AS indentifier ])[,...]`

`column {FOR ORDINALITY|{datatype|XMLTYPE[(SEQUNCE) BY REF ]}[PATH string][DEFALUT]}`

返回XML。

### XML_IS_WELL_FORMED

`xml_is_well_formed(text)`

示例 `SELECT xml_is_well_formed('<abc/>')`

### XML_IS_WELL_FORMED_CONTENT

`xml_is_well_formed_content(text)`

### XML_IS_WELL_FORMED_DOCUMENT

`xml_is_well_formed_document(text)`

### XPATH

`xpath(xpath, xml [, nsarray])`

返回XML。

### XPATH_EXISTS

`xpath_exists(xpath, xml [, nsarray])`

返回布尔值。
