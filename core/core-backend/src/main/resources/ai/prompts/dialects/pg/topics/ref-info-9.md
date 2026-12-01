# 角色、可见性与系统目录 · txid_visible_in_snapshot 至 运算符与谓词

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## txid_visible_in_snapshot

判断普通事务 ID 是否对指定快照可见，子事务 ID 有使用限制。

- `txid_visible_in_snapshot(bigint, txid_snapshot) → boolean`

目录重载（参数 → 返回）

- `txid_visible_in_snapshot(bigint, txid_snapshot) → boolean`

例如 `SELECT txid_visible_in_snapshot(2::bigint,txid_current_snapshot())`。

## unicode_version

返回内置 Unicode 或 ICU 提供的 Unicode 版本。后者要求构建时带 ICU。

- `unicode_version() → text`

目录重载（参数 → 返回）

- `unicode_version() → text`

例如 `unicode_version()`。

## user

返回当前有效角色、会话发起角色或认证身份。CURRENT_ROLE 和 USER 同 CURRENT_USER。SYSTEM_USER 可因认证方式返回 NULL。

- `user → name`

例如 `user`。

## version

服务器构建版本的文字说明。

- `version() → text`

目录重载（参数 → 返回）

- `version() → text`

例如 `version()`。

## 运算符与谓词

- `aclitem = aclitem → boolean`
- `aclitem[] @> aclitem → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
