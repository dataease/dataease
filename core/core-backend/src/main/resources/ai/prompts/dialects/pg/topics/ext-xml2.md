# xml2 · 旧版 XML、XPath 与 XSLT

> 目标库启用了 xml2，需要旧版 XML、XPath 与 XSLT时读。

需要在本数据库启用 xml2 1.1，并可解析扩展所在模式。历史扩展，依赖 libxml2 等构建能力。xpath_table 可执行来源查询，只接受已授权的固定只读来源。XSLT 依实际构建和输入信任范围使用。

例如 `SELECT xpath_number('<r><v>8</v></r>','/r/v')`。结果为8。

## xml_encode_special_chars

把文本实体转义为可嵌入 XML 的字符数据。

- `xml_encode_special_chars(text) → text`

例如 `SELECT xml_encode_special_chars('3 < 8 & 9')`。3 &lt; 8 &amp; 9。

## xml_valid

判断输入文本是否为格式正确的 XML。

- `xml_valid(text) → boolean`

例如 `SELECT xml_valid('<r/>'),xml_valid('<r>')`。(true,false)。

## xpath_bool

将给定 XML 文本上的 XPath 结果转换为布尔值。

- `xpath_bool(text, text) → boolean`

例如 `SELECT xpath_bool('<r><n>8</n></r>','/r/n = 8')`，得到 `true`。

## xpath_list

将匹配节点的文本按指定分隔符连接。

- `xpath_list(text, text) → text`
- `xpath_list(text, text, text) → text`

例如 `SELECT xpath_list('<r><n>8</n><n>9</n></r>','/r/n','|')`。8|9。省略第三参时得到 8,9。

## xpath_nodeset

四参依次传 XML、XPath、整个结果的标签、每个节点的标签。

- `xpath_nodeset(text, text) → text`
- `xpath_nodeset(text, text, text) → text`
- `xpath_nodeset(text, text, text, text) → text`

例如 `SELECT xpath_nodeset('<r><n>8</n></r>','/r/n/text()','rows','v')`。`<rows><v>8</v></rows>`。三参仅包裹各项，两参省略两层标签。

## xpath_number

对 XPath 结果做数值转换。

- `xpath_number(text, text) → real`

例如 `SELECT xpath_number('<r><n>8</n></r>','/r/n')`，得到 `8`。

## xpath_string

获取 XPath 结果的字符串值。

- `xpath_string(text, text) → text`

例如 `SELECT xpath_string('<r><n>red</n></r>','/r/n')`，得到 `red`。

## xpath_table

参数依次为键列、XML 列、来源表、以 | 分隔的 XPath 列表、行过滤条件。首个输出列接收键，后续列与各路径对应。

- `xpath_table(text, text, text, text, text) → SETOF record`

例如 `SELECT * FROM xpath_table('id','doc','demo_article','/r/n','id=1') AS a(id int,n int) ORDER BY n`。若来源行 (1,`<r><n>8</n><n>9</n></r>`)，返回 (1,8)、(1,9)。

## xslt_process

需要 libxslt。前两参是受信任的 XML 和样式表文本，可选第三参按逗号分隔传入参数名和 XPath 表达式。

- `xslt_process(text, text) → text`
- `xslt_process(text, text, text) → text`

例如 `SELECT xslt_process('<r><n>8</n></r>',$x$<xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform"><xsl:output method="text"/><xsl:param name="scale" select="1"/><xsl:template match="/"><xsl:value-of select="/r/n * $scale"/></xsl:template></xsl:stylesheet>$x$,'scale=2')`，得到 `16`。省略第三参时使用样式表中的默认值，得到 8。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/xml2.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/xml2)
