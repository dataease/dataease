# 优化器统计值

> 读取规划器的统计分布时读。

规划器统计属于样本估计，依赖 ANALYZE、访问权限及已有扩展统计对象。

## pg_mcv_list_items

逐行读取扩展统计的最高频组合、出现频率与独立分布估计。

- `pg_mcv_list_items(pg_mcv_list) → setof record`

目录重载（参数 → 返回）

- `pg_mcv_list_items(mcv_list pg_mcv_list, OUT index integer, OUT "values" text[], OUT nulls boolean[], OUT frequency float8, OUT base_frequency float8) → SETOF record`

例如 `SELECT m.* FROM pg_statistic_ext_data d CROSS JOIN LATERAL pg_mcv_list_items(d.stxdmcv) m LIMIT 1`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-statistics.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
