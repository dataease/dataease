# GaussDB 几何、地址、位串、范围与 JSON 类型

> 需要确认几何、地址、位串、范围与 JSON 类型的写法、别名或转换结果时读。

### 几何类型

点、线段、矩形、路径、多边形和圆使用平面坐标。对象类型决定可用的相交或距离运算。

`point`、`lseg`、`box`、`path`、`polygon`、`circle`。

示例表达式 `point '(0,0)' <-> point '(3,4)'`。

### 网络地址类型

CIDR 表示网络前缀，INET 还可表示网内主机，MACADDR 表示链路地址。

`cidr`、`inet`、`macaddr`。

示例表达式 `inet '10.0.2.4' <<= cidr '10.0.0.0/8'`。

### 位串类型

定长位串按位宽工作；显式转成 BIT(n) 时可截断或在右侧补零。

`BIT(n)`、`BIT VARYING(n)`。

示例表达式 `B'101'::bit(5)`。

### UUID类型

UUID 标识符按完整值比较；文本输入可用带连字符的十六进制形式。

`UUID`。

示例表达式 `'12345678-1234-1234-1234-123456789abc'::uuid`。

### JSON/JSONB类型

JSON 保留文本表示，JSONB 面向结构查询。对象键重复时注意 JSONB 的归一化。

`JSON`、`JSONB`。

示例表达式 `'{"qty":3}'::jsonb ->> 'qty'`。

### HLL数据类型

HLL 存储近似基数概要，聚合前同一键应使用同一哈希。

`HLL`、`HLL_HASHVAL`、`hll`。

示例表达式 `hll_cardinality(hll_empty())`。

### 范围类型

右开左闭区间把上界留给下一个区间，适合避免相邻时段重复计数。

`INT4RANGE`、`INT8RANGE`、`NUMRANGE`、`TSRANGE`、`TSTZRANGE`、`DATERANGE`。

示例表达式 `numrange(4,9,'[)') @> 8::numeric`。

### 对象标识符类型

OID 及 REGCLASS 等用于定位已存在的数据库对象。把表转为 REGCLASS 时按当前搜索路径解析。

`OID`、`CID`、`XID`、`TID`、`REGCONFIG`、`REGDICTIONARY`、`REGOPER`、`REGOPERATOR`、`REGPROC`、`REGPROCEDURE`、`REGCLASS`、`REGTYPE`。

示例表达式 `'pg_catalog.pg_class'::regclass`。

[几何类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0338.html) · [网络地址类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0339.html) · [位串类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0340.html) · [UUID类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0342.html) · [JSON/JSONB类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0343.html) · [HLL数据类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0344.html) · [范围类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0345.html) · [对象标识符类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0346.html)
