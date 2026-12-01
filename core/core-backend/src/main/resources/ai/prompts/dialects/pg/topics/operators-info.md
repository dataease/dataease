# 角色、可见性与系统目录的运算符重载

> 按符号和左右操作数类型选择角色、可见性与系统目录操作符时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## *<

- `record *< record → boolean`　小于。

例如 `SELECT a *< a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `f`。

## *<=

- `record *<= record → boolean`　小于等于。

例如 `SELECT a *<= a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `t`。

## *<>

- `record *<> record → boolean`　两项标识不同。

例如 `SELECT a *<> a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `f`。

## *=

- `record *= record → boolean`　两项标识相同。

例如 `SELECT a *= a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `t`。

## *>

- `record *> record → boolean`　大于。

例如 `SELECT a *> a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `f`。

## *>=

- `record *>= record → boolean`　大于等于。

例如 `SELECT a *>= a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `t`。

## -

- `pg_lsn - pg_lsn → numeric`　求差。

例如 `SELECT '0/8000000'::pg_lsn - '0/8000000'::pg_lsn` 得到 `0`。

## <

- `boolean < boolean → boolean`　小于。
- `oid < oid → boolean`　小于。
- `"char" < "char" → boolean`　小于。
- `oidvector < oidvector → boolean`　小于。
- `tid < tid → boolean`　小于。
- `uuid < uuid → boolean`　小于。
- `record < record → boolean`　小于。
- `pg_lsn < pg_lsn → boolean`　小于。
- `anyenum < anyenum → boolean`　小于。
- `xid8 < xid8 → boolean`　小于。

例如 `SELECT true < true` 得到 `f`。

## <=

- `oid <= oid → boolean`　小于等于。
- `"char" <= "char" → boolean`　小于等于。
- `oidvector <= oidvector → boolean`　小于等于。
- `boolean <= boolean → boolean`　小于等于。
- `tid <= tid → boolean`　小于等于。
- `uuid <= uuid → boolean`　小于等于。
- `record <= record → boolean`　小于等于。
- `pg_lsn <= pg_lsn → boolean`　小于等于。
- `anyenum <= anyenum → boolean`　小于等于。
- `xid8 <= xid8 → boolean`　小于等于。

例如 `SELECT 'pg_catalog.pg_class'::regclass::oid <= 'pg_catalog.pg_class'::regclass::oid` 得到 `t`。

## <>

- `boolean <> boolean → boolean`　不相等。
- `tid <> tid → boolean`　不相等。
- `oid <> oid → boolean`　不相等。
- `"char" <> "char" → boolean`　不相等。
- `oidvector <> oidvector → boolean`　不相等。
- `uuid <> uuid → boolean`　不相等。
- `record <> record → boolean`　不相等。
- `pg_lsn <> pg_lsn → boolean`　不相等。
- `xid <> xid → boolean`　不相等。
- `anyenum <> anyenum → boolean`　不相等。
- `xid8 <> xid8 → boolean`　不相等。

例如 `SELECT true <> true` 得到 `f`。

## =

- `boolean = boolean → boolean`　相等。
- `"char" = "char" → boolean`　相等。
- `xid = xid → boolean`　相等。
- `cid = cid → boolean`　相等。
- `tid = tid → boolean`　相等。
- `oid = oid → boolean`　相等。
- `oidvector = oidvector → boolean`　相等。
- `aclitem = aclitem → boolean`　相等。
- `uuid = uuid → boolean`　相等。
- `record = record → boolean`　相等。
- `pg_lsn = pg_lsn → boolean`　相等。
- `anyenum = anyenum → boolean`　相等。
- `xid8 = xid8 → boolean`　相等。

例如 `SELECT true = true` 得到 `t`。

## >

- `boolean > boolean → boolean`　大于。
- `oid > oid → boolean`　大于。
- `"char" > "char" → boolean`　大于。
- `oidvector > oidvector → boolean`　大于。
- `tid > tid → boolean`　大于。
- `uuid > uuid → boolean`　大于。
- `record > record → boolean`　大于。
- `pg_lsn > pg_lsn → boolean`　大于。
- `anyenum > anyenum → boolean`　大于。
- `xid8 > xid8 → boolean`　大于。

例如 `SELECT true > true` 得到 `f`。

## >=

- `oid >= oid → boolean`　大于等于。
- `"char" >= "char" → boolean`　大于等于。
- `oidvector >= oidvector → boolean`　大于等于。
- `boolean >= boolean → boolean`　大于等于。
- `tid >= tid → boolean`　大于等于。
- `uuid >= uuid → boolean`　大于等于。
- `record >= record → boolean`　大于等于。
- `pg_lsn >= pg_lsn → boolean`　大于等于。
- `anyenum >= anyenum → boolean`　大于等于。
- `xid8 >= xid8 → boolean`　大于等于。

例如 `SELECT 'pg_catalog.pg_class'::regclass::oid >= 'pg_catalog.pg_class'::regclass::oid` 得到 `t`。

## @>

- `aclitem[] @> aclitem → boolean`　包含右操作数。

例如 `SELECT acldefault('r',10) @> makeaclitem(10,10,'SELECT',false)`。默认表 ACL 包含所有者对自身授予的 SELECT 权限，返回 true。此处 10 是用于演示的所有者 OID。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
