# Impala 表采样、Iceberg 历史快照与元数据

> 抽样估算大表、重用样本、按时间或快照 ID 查询历史 Iceberg 表时读。

`SELECT COUNT(*) FROM events TABLESAMPLE SYSTEM(10) REPEATABLE(42)` 对支持的文件表按数据文件字节选取约 10% 的数据。抽取完整文件，行数占比可能偏离 10%。REPEATABLE 种子在相同表文件集合下复用同一抽样。按文件组织的维度可能产生抽样偏差。该写法与 Hive 的桶采样语法不同。

支持 Iceberg 的表可查询已保留的快照。`SELECT id FROM history.sales FOR SYSTEM_TIME AS OF '2025-01-01 00:00:00'` 读取给定时间点可见的快照，`FOR SYSTEM_VERSION AS OF 12345` 按实际存在的快照 ID 读取。普通文件表和已过期快照不适用。在支持 Iceberg 元数据表的环境，可查询 `SELECT snapshot_id FROM history.sales.snapshots` 等元数据视图，快照与版本可查 HISTORY、SNAPSHOTS、REFS、METADATA_LOG_ENTRIES。文件及清单可查 MANIFESTS、ENTRIES、DATA_FILES、DELETE_FILES。跨快照版本有 ALL_MANIFESTS、ALL_ENTRIES、ALL_FILES、ALL_DATA_FILES、ALL_DELETE_FILES。实际存在的元数据与 Iceberg 表版本和权限有关。
