# 角色、可见性与系统目录 · txid_visible_in_snapshot 至 运算符与谓词

> 核对数据库版本、服务器构建说明、内置 Unicode 版本或事务快照时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## txid_visible_in_snapshot

判断普通事务 ID 是否对指定快照可见，子事务 ID 有使用限制。

- `txid_visible_in_snapshot(bigint, txid_snapshot) → boolean`

目录重载（参数 → 返回）

- `txid_visible_in_snapshot(bigint, txid_snapshot) → boolean`

例如 `SELECT txid_visible_in_snapshot(2::bigint,txid_current_snapshot())`。

## unicode_version

返回 PostgreSQL 内置的 Unicode 版本。`icu_unicode_version()` 单独报告 ICU 使用的版本。

- `unicode_version() → text`

目录重载（参数 → 返回）

- `unicode_version() → text`

例如 `unicode_version()`。

## user

返回有效角色，与 CURRENT_USER 相同。

- `user → name`

例如 `user`。

## version

返回服务器构建版本的文字说明。需按数字比较版本时，读取 `current_setting('server_version_num')::integer`。

- `version() → text`

目录重载（参数 → 返回）

- `version() → text`

例如 `version()`。

## 运算符与谓词

- `aclitem = aclitem → boolean`
- `aclitem[] @> aclitem → boolean`
