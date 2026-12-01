# XML 提取和生成 · xml_is_well_formed_content 至 运算符与谓词

> 解析 XML、抽取节点或生成文档时读。

需要服务器带 libxml。XPath 表达式使用 XPath 1.0。映射函数对查询文本、表或游标有不同授权与生命周期要求，数据库或模式级映射可能返回大量数据。

## xml_is_well_formed_content

xml_is_well_formed / xml_is_well_formed_content / xml_is_well_formed_document，检查文本能否表示 XML。无后缀形式遵从 xmloption，另两种分别检查内容或单根文档。

目录重载（参数 → 返回）

- `xml_is_well_formed_content(text) → boolean`

例如 `xml_is_well_formed_content('<q/>')`。该样例得到 `t`。

## xml_is_well_formed_document

xml_is_well_formed / xml_is_well_formed_content / xml_is_well_formed_document，检查文本能否表示 XML。无后缀形式遵从 xmloption，另两种分别检查内容或单根文档。

目录重载（参数 → 返回）

- `xml_is_well_formed_document(text) → boolean`

例如 `xml_is_well_formed_document('<q/>')`。该样例得到 `t`。

## xmlagg

聚合拼接多行 XML。

- `xmlagg(xml) → xml`

例如 `SELECT xmlagg(xmlelement(name v,n) ORDER BY n) FROM (VALUES (2),(1)) AS t(n)`。

## xmlcomment

xmltext / xmlcomment，分别生成已转义文本节点与 XML 注释。注释内容需满足 XML 约束。

- `xmlcomment(text) → xml`

目录重载（参数 → 返回）

- `xmlcomment(text) → xml`

例如 `xmlcomment('Q2')`。

## xmlconcat

拼接多个 XML 值。

- `xmlconcat(xml [, ...]) → xml`

例如 `xmlconcat(xml '<q/>',xml '<r/>')`。

## xmlelement

构造指定名称的 XML 节点，可带属性和内容。

- `xmlelement(NAME name [, XMLATTRIBUTES(attvalue [ AS attname ] [, ...]) ] [, content [, ...]]) → xml`

例如 `xmlelement(name sale,xmlattributes(31 as id),'Q2')`。

## xmlexists

xpath / xpath_exists / xmlexists，对 XML 文档执行 XPath 1.0。分别返回 xml[] 或是否有匹配。名称空间可显式绑定。

- `XMLEXISTS(text PASSING [BY {REF|VALUE}] xml [BY {REF|VALUE}]) → boolean`

目录重载（参数 → 返回）

- `xmlexists(text, xml) → boolean`

例如 `xmlexists('/r/v' PASSING XML '<r><v>12</v></r>')`。该样例得到 `t`。

## xmlforest

将多个非空表达式各生成一个命名元素。

- `xmlforest(content [ AS name ] [, ...]) → xml`

例如 `xmlforest(31 as id,'Q2' as label)`。

## xmlpi

构造处理指令。

- `xmlpi(NAME name [, content ]) → xml`

例如 `xmlpi(name report,'Q2')`。

## xmlroot

设置 XML 声明中的版本和独立文档选项。

- `xmlroot(xml, VERSION {text|NO VALUE} [, STANDALONE {YES|NO|NO VALUE} ]) → xml`

例如 `xmlroot(xml '<q/>',version '1.0')`。

## xmltable

在 FROM 中按 XPath 生成多行，并以列定义提取或转换节点。

- `XMLTABLE(
  [ XMLNAMESPACES(namespace_uri AS namespace_name [, ...]), ]
  row_expression PASSING [BY {REF|VALUE}] document_expression [BY {REF|VALUE}]
  COLUMNS name { type [PATH column_expression] [DEFAULT default_expression] [NOT NULL | NULL]
  | FOR ORDINALITY }
  [, ...]
  ) → setof record`

例如 `SELECT * FROM XMLTABLE('/r/v' PASSING XML '<r><v>12</v></r>' COLUMNS qty int PATH '.')`。

## xmltext

xmltext / xmlcomment，分别生成已转义文本节点与 XML 注释。注释内容需满足 XML 约束。

- `xmltext(text) → xml`

目录重载（参数 → 返回）

- `xmltext(text) → xml`

例如 `xmltext('Q2')`。该样例得到 `Q2`。

## xpath

xpath / xpath_exists / xmlexists，对 XML 文档执行 XPath 1.0。分别返回 xml[] 或是否有匹配。名称空间可显式绑定。

- `xpath(xpath text, xml xml [, nsarray text[] ]) → xml[]`

目录重载（参数 → 返回）

- `xpath(text, xml) → xml[]`
- `xpath(text, xml, text[]) → xml[]`

例如 `xpath('/r/v',xml '<r><v>12</v></r>')`。

## xpath_exists

xpath / xpath_exists / xmlexists，对 XML 文档执行 XPath 1.0。分别返回 xml[] 或是否有匹配。名称空间可显式绑定。

- `xpath_exists(xpath text, xml xml [, nsarray text[] ]) → boolean`

目录重载（参数 → 返回）

- `xpath_exists(text, xml) → boolean`
- `xpath_exists(text, xml, text[]) → boolean`

例如 `xpath_exists('/r/v',xml '<r><v>12</v></r>')`。该样例得到 `t`。

## 运算符与谓词

- `xml IS DOCUMENT → boolean`
- `xml IS NOT DOCUMENT → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-xml.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
