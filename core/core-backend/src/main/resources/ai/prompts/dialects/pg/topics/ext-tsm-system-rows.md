# tsm_system_rows · 按目标行数抽样

> 目标库启用了 tsm_system_rows，需要按目标行数抽样时读。

需要在本数据库启用 tsm_system_rows 1.0，并可解析扩展所在模式。在 FROM 的 TABLESAMPLE 中使用 SYSTEM_ROWS(n)，不支持 REPEATABLE。按块取样可能得到聚集样本。

例如 `SELECT * FROM pg_catalog.pg_class TABLESAMPLE SYSTEM_ROWS(3)`。结果为表非空且行数足够时返回三行。
