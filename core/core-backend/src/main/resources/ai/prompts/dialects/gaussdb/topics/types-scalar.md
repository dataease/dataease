# GaussDB 数值、日期、文本和二进制类型

> 需要确认数值、日期、文本和二进制类型的写法、别名或转换结果时读。

### 数值类型

定点数保留业务金额的精度，小数运算优先约定 p、s。浮点数按近似值表示。B 5.7/s1 会影响整数取值和部分别名。

`TINYINT [UNSIGNED]`、`SMALLINT [UNSIGNED]`、`MEDIUMINT [UNSIGNED]`、`INTEGER [UNSIGNED]`、`BINARY_INTEGER`、`BIGINT [UNSIGNED]`、`INT16 [SIGNED]`、`NUMERIC[(p[,s])], DECIMAL[(p[,s])]`、`NUMBER[(p[,s])]`、`SMALLSERIAL`、`SERIAL`、`BIGSERIAL`、`LARGESERIAL`、`REAL, FLOAT4`、`REAL(p,s)`、`DOUBLE PRECISION, FLOAT8`、`DOUBLE`、`DOUBLE(p,s)`、`FLOAT[(p)]`、`FLOAT(p,s)`、`BINARY_DOUBLE`、`DEC[(p[,s])]`、`INTEGER[(p[,s])]`。

示例表达式 `CAST(7.25 AS NUMERIC(8,2))`。

### 货币类型

货币类型的文本显示依赖本地化设置；跨地区报表应同时保留币种字段。

`money`。

示例表达式 `CAST(12.50 AS money)`。

### 布尔类型

逻辑值可为真、假或 NULL，过滤时需明确缺失值的处理。

`BOOLEAN`。

示例表达式 `CAST(NULL AS BOOLEAN) IS NULL`。

### 字符类型

固定长度与可变长度文本在补空格、比较上可能不同。CHAR 和现有物理列的 VARCHAR2 等别名依据数据库兼容模式处理。

`CHAR(n) CHARACTER(n) NCHAR(n)`、`VARCHAR(n) CHARACTER VARYING(n)`、`VARCHAR2(n)`、`NVARCHAR2(n)`、`TEXT`、`CLOB`、`TINYTEXT MEDIUMTEXT LONGTEXT`、`name`、`"char"`。

示例表达式 `CHAR_LENGTH(CAST('云' AS VARCHAR(8)))`。

### 二进制类型

需要按字节处理时明确二进制类型。全密态专用类型随密态列及驱动配置使用。

`BLOB`、`TINYBLOB MEDIUMBLOB LONGBLOB`、`RAW`、`BYTEA`、`BYTEAWITHOUTORDERWITHEQUALCOL`、`BYTEAWITHOUTORDERCOL`、`_BYTEAWITHOUTORDERWITHEQUALCOL`、`_BYTEAWITHOUTORDERCOL`。

示例表达式 `OCTET_LENGTH(DECODE('0a1b','hex'))`。

### 日期/时间类型

单独的 TIME 缺日期，TIMESTAMP 无时区值缺少绝对时点。A 兼容设置可能把 DATE 按带时分秒的类型处理。

`DATE`、`TIME [(p)] [WITHOUT TIME ZONE]`、`TIME [(p)] [WITH TIME ZONE]`、`TIMESTAMP[(p)] [WITHOUT TIME ZONE]`、`TIMESTAMP[(p)][WITH TIME ZONE]`、`SMALLDATETIME`、`INTERVAL DAY (l) TO SECOND (p)`、`INTERVAL [FIELDS] [ (p) ]`、`reltime`、`abstime`、`datetime[(p)]`、`year[(w)]`。

示例表达式 `TIMESTAMP '2025-01-02 03:00:00' + INTERVAL '2 hours'`。

[数值类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0332.html) · [货币类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0333.html) · [布尔类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0334.html) · [字符类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0335.html) · [二进制类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0336.html) · [日期/时间类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0337.html)
