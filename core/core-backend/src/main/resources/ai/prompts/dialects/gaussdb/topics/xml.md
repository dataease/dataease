# GaussDB XML

> 构造 XML、检查格式、运行 XPath 或读取 XML 内容时读。

例如 `xpath('/sales/item', XMLPARSE(DOCUMENT '<sales><item>8</item></sales>'))` 返回命中节点组成的数组。

### database_to_xml

- `database_to_xml(nulls boolean, tableforest boolean, targetns text)` → xml。

### database_to_xml_and_xmlschema

- `database_to_xml_and_xmlschema(nulls boolean, tableforest boolean, targetns text)` → xml。

### database_to_xmlschema

- `database_to_xmlschema(nulls boolean, tableforest boolean, targetns text)` → xml。

### getclobval

- `getclobval(xml)` → CLOB。关联设置 a_format_dev_version, a_format_version。

### getstringval

- `getstringval(xml)` → VARCHAR2。关联设置 a_format_dev_version, a_format_version。

### schema_to_xml

- `schema_to_xml(schema name, nulls boolean, tableforest boolean, targetns text)` → xml。

### schema_to_xml_and_xmlschema

- `schema_to_xml_and_xmlschema(schema name, nulls boolean, tableforest boolean, targetns text)` → xml。

### schema_to_xmlschema

- `schema_to_xmlschema(schema name, nulls boolean, tableforest boolean, targetns text)` → xml。

### table_to_xml

- `table_to_xml(tbl regclass, nulls boolean, tableforest boolean, targetns text)` → xml。

### table_to_xml_and_xmlschema

- `table_to_xml_and_xmlschema(tbl regclass, nulls boolean, tableforest boolean, targetns text)` → xml。

### table_to_xmlschema

- `table_to_xmlschema(tbl regclass, nulls boolean, tableforest boolean, targetns text)` → xml。

### xml_is_well_formed

- `xml_is_well_formed(text)` → bool。

### xml_is_well_formed_content

- `xml_is_well_formed_content(text)` → bool。

### xml_is_well_formed_document

- `xml_is_well_formed_document(text)` → bool。

### xmlagg

- `xmlagg(xml [order_by_clause])` → xml。关联设置 a_format_dev_version, a_format_version。

### xmlcomment

- `xmlcomment(text)` → xml。

### xmlconcat

- `xmlconcat(xml[, ...])` → xml。关联设置 a_format_dev_version, a_format_version。

### xmlelement

- `xmlelement( [ ENTITYESCAPING | NOENTITYESCAPING ] { [ NAME ] element_name | EVALNAME element_name } [ , xmlattributes( [ ENTITYESCAPING | NOENTITYESCAPING ] value [ [ AS ] attname | AS EVALNAME attname ] [ , ... ] ) ] [ , content [ [ AS ] alias ] [ , ... ] ] )` → xml。

### xmlexists

- `xmlexists(text passing [BY REF] xml [BY REF])` → bool。

### xmlforest

- `xmlforest(content [AS name] [, ...])` → xml。

### xmlparse

- `xmlparse ( { DOCUMENT | CONTENT } value [wellformed])` → xml。

### xmlpi

- `xmlpi(name target [, content])` → xml。

### xmlroot

- `xmlroot(xml, version text | no value [, standalone yes|no|no value])`

### xmlsequence

- `xmlsequence(xml)`

### xmlserialize

- `xmlserialize( { DOCUMENT | CONTENT } value AS type )` → xml。

### xpath

- `xpath(xpath, xml [, nsarray])` → xml。

### xpath_exists

- `xpath_exists(xpath, xml [, nsarray])` → bool。

[华为云 GaussDB 集中式 V2.0-8.x · XML类型函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0411.html)
