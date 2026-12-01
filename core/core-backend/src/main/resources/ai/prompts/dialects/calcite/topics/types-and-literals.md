# Calcite 类型、字面量与时间间隔

> 选择精确金额、浮点数、字符或二进制类型，表示日期、时间戳、空值或带单位的时长时读。

- 布尔、空值　TRUE、FALSE 是 BOOLEAN。比较遇到 NULL 可产生 UNKNOWN。用 `CAST(NULL AS INTEGER)`
  给空值指定类型。
- 精确数值　TINYINT、SMALLINT、INTEGER（INT）、BIGINT 是 1、2、4、8 字节有符号整数。DECIMAL(p,s) 的 p
  是总位数，s 是小数位数。DEC 和 NUMERIC 是其别名。`CAST('2.75' AS DECIMAL(5,2))` 得到 2.75。
- 近似数值　REAL、FLOAT、DOUBLE PRECISION 用于浮点运算。字面量 `2E0` 为近似数值，`2.0` 为定点数。
  金额需要确定的小数位时指定 DECIMAL。
- 字符　CHAR(n) / CHARACTER(n) 定长，VARCHAR(n) / CHARACTER VARYING(n) 变长。单引号包字符串，
  两个单引号表示字符串内的引号，如 `'O''Brien'`。字符集前缀如 `_LATIN1'abc'`，Unicode 转义如 `U&'a\0062'`。
- 二进制　BINARY(n) 定长、VARBINARY(n) / BINARY VARYING(n) 变长。十六进制 `X'4142'` 是两个字节，
  `OCTET_LENGTH(X'4142')` 返回 2。
- 日历值　`DATE '2025-01-09'`、`TIME '12:30:00'`、`TIMESTAMP '2025-01-09 12:30:00'`
  分别表示日期、当日时间、当地日期时间。TIME(p) / TIMESTAMP(p) 的 p 是小数秒精度。普通 TIMESTAMP 和
  TIMESTAMP WITHOUT TIME ZONE 使用相同的类型。
- 带时区语义　`TIMESTAMP WITH LOCAL TIME ZONE '2024-01-12 14:30:01'` 在本宿主实测得到
  TIMESTAMP_WITH_LOCAL_TIME_ZONE。会话时区参与显示和解释时间点。上游类型表另列 TIMESTAMP WITH TIME
  ZONE，本宿主默认解析器拒绝将值 CAST 到该类型。
- 时长　年月间隔 `INTERVAL '1-02' YEAR TO MONTH` 表示 14 个月。日时间隔
  `INTERVAL '1 02:30:00' DAY TO SECOND` 表示 1 天 2.5 小时。不要把一个月固定折算为 30 天。

YEAR、QUARTER、MONTH、WEEK、DAY、HOUR、MINUTE、SECOND 可用于相应间隔形式。EXTRACT 另可使用 DOW、DOY、
EPOCH 等字段。当前包实测 `INTERVAL '1' DAY + INTERVAL '2' DAY` 得到 3 天，相减 3 天与 1 天得到 2 天；
一元 + 保留符号，`-INTERVAL '1' DAY` 得到负 1 天。按月截断用 `FLOOR(ts TO MONTH)`。

ROW、ARRAY、MULTISET、MAP 的构造和取值见集合专题。ANY 表示泛型参数族，UNKNOWN 是类型解析占位。CURSOR
仅用于声明接受查询结果的表函数参数。GEOMETRY 和 ST 空间函数依赖空间扩展，本宿主默认配置拒绝 GEOMETRY。

来源为
[Calcite 1.35.0 数据类型](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#data-types)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
