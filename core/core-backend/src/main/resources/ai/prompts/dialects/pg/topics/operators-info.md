# 角色、可见性与系统目录的运算符重载

> 比较复合记录的二进制表示、日志位置差或 ACL 权限项时读。

复合记录的 `*=`、`*<>`、`*<`、`*<=`、`*>`、`*>=` 比较内部二进制表示。同一业务值可能有不同表示；业务上的相等或排序应选常规比较符并按字段类型比较。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## *<

- `record *< record → boolean`　小于。

例如 `SELECT a *< a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `f`。

## *<=

- `record *<= record → boolean`　小于等于。

例如 `SELECT a *<= a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `t`。

## *<>

- `record *<> record → boolean`　二进制表示不同。

例如 `SELECT a *<> a FROM pg_catalog.pg_class AS a LIMIT 1` 得到 `f`。

## *=

- `record *= record → boolean`　二进制表示相同。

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
