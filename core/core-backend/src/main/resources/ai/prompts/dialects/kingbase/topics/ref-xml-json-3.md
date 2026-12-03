# XML 与 JSON · XMLTABLE 至 XPATH_EXISTS

> 在 KingbaseES V8 查 XML 与 JSON 的参数、写法或返回结果时读。

### XMLTABLE

SQL 编辑器可以用 PostgreSQL 的 XMLTABLE 把匹配的节点展开为带类型列的行集。
每个 v 产生一行，此例依次得到整数 1、2。计算字段的单行公式不能直接绑定这个行集，可先在数据集 SQL 中生成 qty 列。

```sql
SELECT t.qty
FROM XMLTABLE('/r/v'
  PASSING XMLPARSE(DOCUMENT '<r><v>1</v><v>2</v></r>')
  COLUMNS qty integer PATH '.') AS t
ORDER BY t.qty
```

### XML_IS_WELL_FORMED

`xml_is_well_formed(text)`

示例 `SELECT xml_is_well_formed('<abc/>')`

### XML_IS_WELL_FORMED_CONTENT

`xml_is_well_formed_content(text)`

### XML_IS_WELL_FORMED_DOCUMENT

`xml_is_well_formed_document(text)`

### XPATH

`xpath(xpath, xml [, nsarray])`

匹配节点组成 XML 数组。两个匹配节点的第一维长度为 2；无匹配时得到空数组。
V009R001C010 的 PG 模式用 pg_typeof 显示 xml[]，SQL Server 模式显示 xml{}。

### XPATH_EXISTS

`xpath_exists(xpath, xml [, nsarray])`

返回布尔值。
