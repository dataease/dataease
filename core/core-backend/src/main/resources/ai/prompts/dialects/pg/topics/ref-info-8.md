# 角色、可见性与系统目录 · session_user 至 txid_status

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## session_user

返回当前有效角色、会话发起角色或认证身份。CURRENT_ROLE 和 USER 同 CURRENT_USER。SYSTEM_USER 可因认证方式返回 NULL。

- `session_user → name`

目录重载（参数 → 返回）

- `session_user() → name`

例如 `session_user`。

## shobj_description

读取目录对象、表列或共享对象上的注释。未设置可返回 NULL。

- `shobj_description(object oid, catalog name) → text`

目录重载（参数 → 返回）

- `shobj_description(oid, name) → text`

例如 `SELECT shobj_description(oid,'pg_database') FROM pg_database WHERE datname=current_database()`。

## system_user

返回当前有效角色、会话发起角色或认证身份。CURRENT_ROLE 和 USER 同 CURRENT_USER。SYSTEM_USER 可因认证方式返回 NULL。

- `system_user → text`

目录重载（参数 → 返回）

- `system_user() → text`

例如 `system_user`。

## to_regclass

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regclass(text) → regclass`

目录重载（参数 → 返回）

- `to_regclass(text) → regclass`

例如 `SELECT to_regclass('pg_catalog.pg_class')`。

## to_regcollation

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regcollation(text) → regcollation`

目录重载（参数 → 返回）

- `to_regcollation(text) → regcollation`

例如 `SELECT to_regcollation('C')`。

## to_regnamespace

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regnamespace(text) → regnamespace`

目录重载（参数 → 返回）

- `to_regnamespace(text) → regnamespace`

例如 `SELECT to_regnamespace('pg_catalog')`。

## to_regoper

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regoper(text) → regoper`

目录重载（参数 → 返回）

- `to_regoper(text) → regoper`

例如 `SELECT to_regoper('+')`。

## to_regoperator

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regoperator(text) → regoperator`

目录重载（参数 → 返回）

- `to_regoperator(text) → regoperator`

例如 `SELECT to_regoperator('+(integer,integer)')`。

## to_regproc

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regproc(text) → regproc`

目录重载（参数 → 返回）

- `to_regproc(text) → regproc`

例如 `SELECT to_regproc('pg_catalog.current_database')`。

## to_regprocedure

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regprocedure(text) → regprocedure`

目录重载（参数 → 返回）

- `to_regprocedure(text) → regprocedure`

例如 `SELECT to_regprocedure('abs(integer)')`。

## to_regrole

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regrole(text) → regrole`

目录重载（参数 → 返回）

- `to_regrole(text) → regrole`

例如 `SELECT to_regrole(current_user)`。

## to_regtype

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regtype(text) → regtype`

目录重载（参数 → 返回）

- `to_regtype(text) → regtype`

例如 `SELECT to_regtype('integer')`。

## to_regtypemod

按名称与可选签名解析相应类型的目录标识。找不到时返回 NULL。to_regtypemod 提取类型修饰信息。

- `to_regtypemod(text) → integer`

目录重载（参数 → 返回）

- `to_regtypemod(text) → integer`

例如 `SELECT to_regtypemod('varchar(8)')`。

## txid_current_if_assigned

获取本事务已分配的 ID，尚未分配则返回 NULL。

- `txid_current_if_assigned() → bigint`

目录重载（参数 → 返回）

- `txid_current_if_assigned() → bigint`

例如 `txid_current_if_assigned()`。

## txid_current_snapshot

取得当前快照，txid 系列为早期兼容接口。

- `txid_current_snapshot() → txid_snapshot`

目录重载（参数 → 返回）

- `txid_current_snapshot() → txid_snapshot`

例如 `txid_current_snapshot()`。

## txid_snapshot_xip

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `txid_snapshot_xip(txid_snapshot) → setof bigint`

目录重载（参数 → 返回）

- `txid_snapshot_xip(txid_snapshot) → SETOF bigint`

例如 `SELECT txid_snapshot_xip(txid_current_snapshot()) LIMIT 1`。

## txid_snapshot_xmax

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `txid_snapshot_xmax(txid_snapshot) → bigint`

目录重载（参数 → 返回）

- `txid_snapshot_xmax(txid_snapshot) → bigint`

例如 `SELECT txid_snapshot_xmax(txid_current_snapshot())`。

## txid_snapshot_xmin

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `txid_snapshot_xmin(txid_snapshot) → bigint`

目录重载（参数 → 返回）

- `txid_snapshot_xmin(txid_snapshot) → bigint`

例如 `SELECT txid_snapshot_xmin(txid_current_snapshot())`。

## txid_status

查询可追踪事务是否正在运行、已提交或已中止。记录过旧时可返回 NULL。

- `txid_status(bigint) → text`

目录重载（参数 → 返回）

- `txid_status(bigint) → text`

例如 `SELECT txid_status(2::bigint)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
