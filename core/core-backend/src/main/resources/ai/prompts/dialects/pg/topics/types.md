# 列类型、别名与类型族

> 确认类型别名、整数与金额精度、时区、复合类型、范围、枚举或类型推导时读。

smallint/int2、integer/int/int4、bigint/int8 为有符号 2/4/8 字节整数。smallserial/serial2、serial/serial4、bigserial/serial8 是建表时的序列简写，查询读取的是对应整数。numeric/decimal 为十进制定点或任意精度，real/float4 与 double precision/float8 为近似值，money 的显示与小数位受 lc_monetary 影响。boolean/bool 表示真、假或空值。

text 可变长。character varying/varchar(n) 约束字符数。character/char(n) 在存储时补空格。bytea 为字节串。bit(n) 固定位数，bit varying/varbit(n) 可变。date 只有日期。time[(p)] [without time zone]、time with time zone/timetz 表示时间。timestamp [without time zone] 是本地年月日时分秒。timestamp with time zone/timestamptz 表示时间点，按会话时区显示。interval 保存月、日及更细粒度的时差。

point、line、lseg、box、path、polygon、circle 是平面几何类型。inet 保存主机地址及掩码，cidr 表示网段，macaddr、macaddr8 表示两种长度的硬件地址。uuid 为 128 位标识。json 保留输入文本，jsonb 规范化，适于包含判断和索引。jsonpath 是 SQL/JSON 路径表达式。xml 表示 XML 文档或内容。tsvector 为标准化词元，tsquery 为全文查询条件。pg_lsn 表示 WAL 位置，pg_snapshot 表示事务可见性快照，txid_snapshot 为旧格式。

用户定义 enum 的比较按声明顺序。domain 继承基础类型并附加约束。复合类型按字段访问。每个具体类型可对应数组类型。内置范围 int4range/int8range/numrange/daterange/tsrange/tstzrange 接收同型上下界及可选边界字符串，默认左闭右开。相应 int4multirange/int8multirange/nummultirange/datemultirange/tsmultirange/tstzmultirange 保存不连续区间。OID 别名 regclass、regprocedure、regtype 等在名称解析时读取目录。anyelement/anyarray/anyrange 要求同族类型一致。anycompatible 族尝试归并为共同类型。record 带结构信息。internal、cstring、触发器等伪类型由数据库内部调用。

`SELECT upper(daterange(DATE '2025-03-01', DATE '2025-04-01'))` 得到 2025-04-01，边界当天不属于该区间。

PostgreSQL 17.12，2026-12-01 核对。[类型总表](https://www.postgresql.org/docs/17/datatype.html) · [范围](https://www.postgresql.org/docs/17/rangetypes.html) · [类型转换](https://www.postgresql.org/docs/17/typeconv.html)
