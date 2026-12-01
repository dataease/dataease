# xml2 · 旧版 XML、XPath 与 XSLT

> 目标库启用了 xml2，需要旧版 XML、XPath 与 XSLT时读。

需要在本数据库启用 xml2 1.1，并可解析扩展所在模式。历史扩展，依赖 libxml2 等构建能力。xpath_table 可执行来源查询，只接受已授权的固定只读来源。XSLT 依实际构建和输入信任范围使用。

例如 `SELECT xpath_number('<r><v>8</v></r>','/r/v')`。结果为8。

## xml_encode_special_chars

将字符转义供 XML 使用，或检查文本是否为合法 XML。

- `xml_encode_special_chars(text) → text`

例如 `SELECT xml_encode_special_chars('Q2'::text)`。

## xml_valid

将字符转义供 XML 使用，或检查文本是否为合法 XML。

- `xml_valid(text) → boolean`

例如 `SELECT xml_valid('Q2'::text)`。

## xpath_bool

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_bool(text, text) → boolean`

例如 `SELECT xpath_bool('Q2'::text,'Q2'::text)`。

## xpath_list

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_list(text, text) → text`
- `xpath_list(text, text, text) → text`

例如 `SELECT xpath_list('Q2'::text,'Q2'::text)`。

## xpath_nodeset

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_nodeset(text, text) → text`
- `xpath_nodeset(text, text, text) → text`
- `xpath_nodeset(text, text, text, text) → text`

例如 `SELECT xpath_nodeset('Q2'::text,'Q2'::text)`。

## xpath_number

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_number(text, text) → real`

例如 `SELECT xpath_number('Q2'::text,'Q2'::text)`。

## xpath_string

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_string(text, text) → text`

例如 `SELECT xpath_string('Q2'::text,'Q2'::text)`。

## xpath_table

执行 XPath，按函数返回布尔、列表、节点、数字、文本或关系行集。

- `xpath_table(text, text, text, text, text) → SETOF record`

## xslt_process

按 XSLT 样式表转换 XML 文档。依赖构建支持。

- `xslt_process(text, text) → text`
- `xslt_process(text, text, text) → text`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/xml2.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/xml2)
