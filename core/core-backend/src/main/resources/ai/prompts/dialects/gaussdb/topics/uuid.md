# GaussDB 通用标识符

> 区分 RAW、字符串和数值类型的标识符时读。

例如 `pg_typeof(sys_guid())` 可辨别 RAW 标识符，再决定是否转换成文本展示。

### sys_guid

- `sys_guid()` → raw。

### uuid

- `uuid()` → varchar。

### uuid_short

- `uuid_short()` → uint64。数值标识依赖实例的生成条件。与文本 UUID 映射时保留类型差异。

[华为云 GaussDB 集中式 V2.0-8.x · 通用标识符函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0415.html)
