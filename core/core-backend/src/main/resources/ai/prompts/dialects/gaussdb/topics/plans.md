# GaussDB 计划管理查询

> 查看已有执行计划或历史时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM GS_SPM_DISPLAY_PLANS(sql_hash)` 读取已知 SQL 哈希对应的计划，哈希应来自本库已有记录。

### GS_SPM_DISPLAY_PLANS

- `GS_SPM_DISPLAY_PLANS(sql_hash)`

### GS_SPM_GET_PLAN_HISTORY

- `GS_SPM_GET_PLAN_HISTORY(sql_input_hash, history_time)`

[华为云 GaussDB 集中式 V2.0-8.x · SPM计划管理函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0397.html)
