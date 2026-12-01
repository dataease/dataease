# GaussDB 触发器定义

> 查询触发器定义文本时读。

例如 `SELECT pg_get_triggerdef(oid) FROM pg_trigger WHERE tgname = 'orders_audit'` 用元数据取定义；没有匹配对象时结果为空。

### pg_get_triggerdef

- `pg_get_triggerdef(oid)` → text。
- `pg_get_triggerdef(oid, boolean)` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 触发器函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0399.html)
