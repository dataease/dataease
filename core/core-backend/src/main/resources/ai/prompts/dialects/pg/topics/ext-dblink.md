# dblink · 远端连接状态

> 目标库启用了 dblink，需要远端连接状态时读。

需要在本数据库启用 dblink 1.2，并可解析扩展所在模式。远程查询另有连接、凭据、权限及副作用边界。现有连接状态可按权限读取。业务数据集只访问已授权数据源。


示例使用已授权的本地表 demo_item(id integer PRIMARY KEY,label text)，其中含 (1,'blue')。连接状态示例假设本会话已有名为 report_link 的连接。

## dblink_build_sql_delete

依次传本地表名、主键列在表中的序号向量、键列数、目标键值数组。示例表 demo_item(id integer PRIMARY KEY,label text)。

- `dblink_build_sql_delete(text, int2vector, integer, text[]) → text`

例如 `SELECT dblink_build_sql_delete('demo_item','1'::int2vector,1,ARRAY['9'])`。返回以目标 id=9 为条件的 DELETE 文本。

## dblink_build_sql_insert

前三参标识表和键列，第四参定位本地源行，第五参替换为目标主键。

- `dblink_build_sql_insert(text, int2vector, integer, text[], text[]) → text`

例如 `SELECT dblink_build_sql_insert('demo_item','1'::int2vector,1,ARRAY['1'],ARRAY['9'])`。本地行 (1,blue) 生成插入 (9,blue) 的文本。

## dblink_build_sql_update

按第四参定位本地行，使用第五参构造目标键和目标条件。生成 SQL 的三个函数都只返回文本。

- `dblink_build_sql_update(text, int2vector, integer, text[], text[]) → text`

例如 `SELECT dblink_build_sql_update('demo_item','1'::int2vector,1,ARRAY['1'],ARRAY['9'])`。生成按 id=9 更新为源行数据的文本。

## dblink_current_query

读取当前后端收到的命令字符串。

- `dblink_current_query() → text`

例如 `SELECT dblink_current_query()`。返回包含本次 SELECT 的查询文本。

## dblink_error_message

读取当前会话中指定 dblink 连接的最近错误消息。

- `dblink_error_message(text) → text`

例如 `SELECT dblink_error_message('report_link')`。已有命名连接且最近操作成功时返回 OK。

## dblink_get_connections

列出本会话已经打开的命名连接。

- `dblink_get_connections() → text[]`

例如 `SELECT dblink_get_connections()`。仅有名为 report_link 的连接时返回 {report_link}，没有命名连接时为 SQL NULL。

## dblink_get_pkey

表名指向本地关系。position 按主键列顺序从 1 起计。

- `dblink_get_pkey(text) → SETOF dblink_pkey_results`

例如 `SELECT position,colname FROM dblink_get_pkey('demo_item') ORDER BY position`。主键为单列 id 时返回 (1,id)。

## dblink_is_busy

检查现有命名连接能否立即取回结果。

- `dblink_is_busy(text) → integer`

例如 `SELECT dblink_is_busy('report_link')`。已有连接空闲时为 0，异步结果仍在等待时为 1。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/dblink.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/dblink)
