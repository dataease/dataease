# GaussDB 工作负载规则统计

> 查看已存在的 SQL 限流规则统计时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM gs_get_workload_rule_stat(-1)` 读取所有规则的拦截次数，需要 SYSADMIN，且适用于 non-PDB。

- `gs_get_workload_rule_stat(rule_id)` 需 SYSADMIN 权限。限 non-PDB。

[华为云 GaussDB 集中式 V2.0-8.x · SQL限流函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0416.html)
