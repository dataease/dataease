# TiDB 计划、摘要、行键与分片诊断

> 计算 SQL 摘要（语句指纹）、解释执行计划摘要、还原索引键、读行级校验值或识别分片散列时读。

- TIDB_DECODE_PLAN(encoded_plan) 解码计划文本。TIDB_DECODE_BINARY_PLAN(encoded_plan) 解码二进制计划，来源依赖 tidb_generate_binary_plan。TIDB_ENCODE_SQL_DIGEST(sql_text) 返回规范化 SQL 摘要，同结构不同常量可有相同摘要。`TIDB_DECODE_SQL_DIGESTS(json_array[,truncate_length])` 返回可匹配的规范化 SQL 数组，匹配依赖语句汇总的保留窗口并需要 PROCESS 权限，未命中项为 JSON null。
- TIDB_ENCODE_RECORD_KEY(db_name,table_name,handle,... ) 返回十六进制行键。TIDB_ENCODE_INDEX_KEY(db_name,table_name,index_name,index_value,...[,handle,...]) 编码索引键，句柄列数/顺序取决于主键和索引种类。TIDB_DECODE_KEY(hex_key) 将可解码的键转成带表/行/索引信息的文本。TIDB_MVCC_INFO(hex_key) 返回该存储键的版本信息；只针对明确授权的诊断对象。
- TIDB_ROW_CHECKSUM() 取指定行的校验值，需要开启 tidb_enable_row_level_checksum，且须采用支持的 FastPlan（例如主键点查）；旧行可能没有校验值。TIDB_IS_DDL_OWNER() 返回当前节点是否为 DDL owner 的 0/1。
- `TIDB_SHARD(integer)` 返回用于分散索引写热点的分片值，`VITESS_HASH(integer)` 返回与 Vitess HASH 兼容的整数哈希。数据迁移才能按其结果核对映射。示例 `SELECT TIDB_ENCODE_SQL_DIGEST('SELECT 1') = TIDB_ENCODE_SQL_DIGEST('SELECT 2')` 预期为 1。
