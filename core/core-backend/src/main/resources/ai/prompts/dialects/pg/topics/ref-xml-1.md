# XML 提取和生成 · cursor_to_xml 至 xml_is_well_formed

> 解析 XML、抽取节点或生成文档时读。

需要服务器带 libxml。XPath 表达式使用 XPath 1.0。映射函数对查询文本、表或游标有不同授权与生命周期要求，数据库或模式级映射可能返回大量数据。

## cursor_to_xml

每次提取至多 count 行并推进游标位置，再把记录序列化为 XML。此接口改变后续 FETCH 的起点，归入有会话副作用的接口。

目录重载（参数 → 返回）

- `cursor_to_xml(cursor refcursor, count integer, nulls boolean, tableforest boolean, targetns text) → xml`

## cursor_to_xmlschema

从已打开游标的结果列与类型推导 XML Schema。该接口没有 count 参数。

目录重载（参数 → 返回）

- `cursor_to_xmlschema(cursor refcursor, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT cursor_to_xmlschema('report_cursor'::refcursor,true,false,'')`。report_cursor 须为本事务已打开的游标。返回其结果集的 XSD。

## database_to_xml

当前数据库的可访问关系，序列化成 XML 内容。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `database_to_xml(nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT database_to_xml(true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## database_to_xml_and_xmlschema

当前数据库的可访问关系，返回 XML 及描述其结构的 Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `database_to_xml_and_xmlschema(nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT database_to_xml_and_xmlschema(true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## database_to_xmlschema

当前数据库的可访问关系，推导 XML Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `database_to_xmlschema(nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT database_to_xmlschema(true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## query_to_xml

可信的只读查询结果，序列化成 XML 内容。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `query_to_xml(query text, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT query_to_xml('SELECT 8 AS qty',true,false,'')`。

## query_to_xml_and_xmlschema

可信的只读查询结果，返回 XML 及描述其结构的 Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `query_to_xml_and_xmlschema(query text, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT query_to_xml_and_xmlschema('SELECT 8 AS qty',true,false,'')`。

## query_to_xmlschema

可信的只读查询结果，推导 XML Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `query_to_xmlschema(query text, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT query_to_xmlschema('SELECT 8 AS qty',true,false,'')`。

## schema_to_xml

指定模式内可访问关系，序列化成 XML 内容。需 XML 支持、对象读取权限及适合的结果规模。

- `schema_to_xml(schema name, nulls boolean,
  tableforest boolean, targetns text)
  schema_to_xmlschema(schema name, nulls boolean,
  tableforest boolean, targetns text)
  schema_to_xml_and_xmlschema(schema name, nulls boolean,
  tableforest boolean, targetns text)
  database_to_xml(nulls boolean,
  tableforest boolean, targetns text)
  database_to_xmlschema(nulls boolean,
  tableforest boolean, targetns text)
  database_to_xml_and_xmlschema(nulls boolean,
  tableforest boolean, targetns text) → xml`

目录重载（参数 → 返回）

- `schema_to_xml(schema name, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT schema_to_xml('demo',true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## schema_to_xml_and_xmlschema

指定模式内可访问关系，返回 XML 及描述其结构的 Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `schema_to_xml_and_xmlschema(schema name, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT schema_to_xml_and_xmlschema('demo',true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## schema_to_xmlschema

指定模式内可访问关系，推导 XML Schema。需 XML 支持、对象读取权限及适合的结果规模。

目录重载（参数 → 返回）

- `schema_to_xmlschema(schema name, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT schema_to_xmlschema('demo',true,false,'')`。以当前角色可读的表为输入。请在小型示例库使用。

## table_to_xml

指定关系，序列化成 XML 内容。需 XML 支持、对象读取权限及适合的结果规模。

- `table_to_xml(tbl regclass, nulls boolean,
  tableforest boolean, targetns text)
  query_to_xml(query text, nulls boolean,
  tableforest boolean, targetns text)
  cursor_to_xml(cursor refcursor, count integer, nulls boolean,
  tableforest boolean, targetns text) → xml`

目录重载（参数 → 返回）

- `table_to_xml(tbl regclass, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT table_to_xml('pg_catalog.pg_class'::regclass,true,true,'Q2'::text)`。

## table_to_xml_and_xmlschema

指定关系，返回 XML 及描述其结构的 Schema。需 XML 支持、对象读取权限及适合的结果规模。

- `table_to_xml_and_xmlschema(tbl regclass, nulls boolean,
  tableforest boolean, targetns text)
  query_to_xml_and_xmlschema(query text, nulls boolean,
  tableforest boolean, targetns text) → xml`

目录重载（参数 → 返回）

- `table_to_xml_and_xmlschema(tbl regclass, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT table_to_xml_and_xmlschema('pg_catalog.pg_class'::regclass,true,true,'Q2'::text)`。

## table_to_xmlschema

指定关系，推导 XML Schema。需 XML 支持、对象读取权限及适合的结果规模。

- `table_to_xmlschema(tbl regclass, nulls boolean,
  tableforest boolean, targetns text)
  query_to_xmlschema(query text, nulls boolean,
  tableforest boolean, targetns text)
  cursor_to_xmlschema(cursor refcursor, nulls boolean,
  tableforest boolean, targetns text) → xml`

目录重载（参数 → 返回）

- `table_to_xmlschema(tbl regclass, nulls boolean, tableforest boolean, targetns text) → xml`

例如 `SELECT table_to_xmlschema('pg_catalog.pg_class'::regclass,true,true,'Q2'::text)`。

## xml_is_well_formed

xml_is_well_formed / xml_is_well_formed_content / xml_is_well_formed_document，检查文本能否表示 XML。无后缀形式遵从 xmloption，另两种分别检查内容或单根文档。

- `xml_is_well_formed(text)
  xml_is_well_formed_document(text)
  xml_is_well_formed_content(text) → boolean`

目录重载（参数 → 返回）

- `xml_is_well_formed(text) → boolean`

例如 `xml_is_well_formed('<q/>')`。该样例得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-xml.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
