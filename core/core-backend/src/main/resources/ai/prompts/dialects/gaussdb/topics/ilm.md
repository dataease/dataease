# GaussDB 行存压缩策略

> 查看对象的生命周期策略时读。

需核对实例功能和当前用户权限。

例如对已知策略 ID 调用 `pg_get_ilmdef(policy_id)`，其中 policy_id 为 integer。结果为策略定义文本。

- `pg_get_ilmdef(pidx integer)` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 行存压缩系统函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0396.html)
