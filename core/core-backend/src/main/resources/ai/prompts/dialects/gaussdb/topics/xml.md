# GaussDB XML

> 构造 XML、检查格式、运行 XPath 或读取 XML 内容时读。

例如 `xpath('/sales/item', XMLPARSE(DOCUMENT '<sales><item>8</item></sales>'))` 返回命中节点组成的数组。

### getclobval

- `getclobval(xml)` → CLOB。关联设置 a_format_dev_version, a_format_version。

### getstringval

- `getstringval(xml)` → VARCHAR2。关联设置 a_format_dev_version, a_format_version。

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

- `XMLSERIALIZE({ DOCUMENT | CONTENT } value AS type)` 按 AS 指定的目标字符类型序列化。
  集中式手册的返回类型栏标作 xml，但描述为字符串。openGauss 5.0.0 A 模式的
  `pg_typeof(XMLSERIALIZE(CONTENT XMLPARSE(DOCUMENT '<r/>') AS text))` 返回 text；
  商业集中式实例需实测结果类型。

### xpath

- `xpath(xpath, xml [, nsarray])`。厂商描述和示例返回 XML 数组，但返回类型一栏写 xml。绑定结果时在目标库核对 `pg_typeof(xpath(...))`。

如需把匹配的文本节点拆行，可在 FROM 中使用 PostgreSQL 的 `unnest(xpath('/r/v/text()', x))`，
再用 XMLSERIALIZE 转为文本。该写法也适用于已核验的 openGauss 5.0.0 A 模式。

### xpath_exists

- `xpath_exists(xpath, xml [, nsarray])` → bool。
