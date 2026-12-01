# GaussDB 类型转换（abstime_text 至 timestamptz_to_smalldatetime）

> 格式化金额或日期、解析文本、强制类型转换时读。

例如 `CAST('12.70' AS NUMERIC(6,2))` 显式选择目标精度。模板函数另需匹配输入格式。

### abstime_text

- `abstime_text(abstime)` → text。

### abstime_to_smalldatetime

- `abstime_to_smalldatetime(abstime)` → smalldatetime。

### bigint_tid

- `bigint_tid(bigint)` → tid。

### bit2coding

- `bit2coding(text)` → int。

### bit4coding

- `bit4coding(text)` → int。

### bool_int1

- `bool_int1(boolean)` → tinyint。

### bool_int2

- `bool_int2(boolean)` → smallint。

### bool_int8

- `bool_int8(boolean)` → bigint。

### bpchar_date

- `bpchar_date(character)` → date。

### bpchar_float4

- `bpchar_float4(character)` → real。

### bpchar_float8

- `bpchar_float8(character)` → double precision。

### bpchar_int4

- `bpchar_int4(character)` → integer。

### bpchar_int8

- `bpchar_int8(character)` → bigint。

### bpchar_numeric

- `bpchar_numeric(character)` → numeric。

### bpchar_timestamp

- `bpchar_timestamp(character)` → timestamp without time zone。

### bpchar_to_smalldatetime

- `bpchar_to_smalldatetime(character)` → smalldatetime。

### bytea_blob

- `bytea_blob(any)` → blob。

### cash_words

- `cash_words(money)`

### cast

- `cast(x as y [DEFAULT z ON CONVERSION ERROR][,fmt])` 关联设置 a_format_dev_version, a_format_version, b_format_dev_version, b_format_version, sql_compatibility。显式指定目标类型，数据无法转换时按该签名的规则处理。
- `cast(x AS {SIGNED | UNSIGNED} [INT | INTEGER])` 显式指定目标类型，数据无法转换时按该签名的规则处理。

### cast_varchar2_to_raw_for_histogram

- `cast_varchar2_to_raw_for_histogram(varchar2)` → raw。

### convert

- `convert(expr, type)` 含 B 兼容限定条件。

### date_bpchar

- `date_bpchar(date)` → character。

### date_text

- `date_text(date)` → text。

### date_varchar

- `date_varchar(date)` → character varying。

### f4toi1

- `f4toi1(real)` → tinyint。

### f8toi1

- `f8toi1(double precision)` → tinyint。

### float4_bpchar

- `float4_bpchar(real)` → character。

### float4_text

- `float4_text(real)` → text。

### float4_varchar

- `float4_varchar(real)` → character varying。

### float8_bpchar

- `float8_bpchar(double precision)` → character。

### float8_interval

- `float8_interval(double precision)` → interval。

### float8_text

- `float8_text(double precision)` → text。

### float8_varchar

- `float8_varchar(double precision)` → character varying。

### hextoraw

- `hextoraw(text)` → raw。

### i1tof4

- `i1tof4(tinyint)` → real。

### i1tof8

- `i1tof8(tinyint)` → double precision。

### i1toi2

- `i1toi2(tinyint)` → smallint。

### i1toi4

- `i1toi4(tinyint)` → integer。

### i1toi8

- `i1toi8(tinyint)` → bigint。

### i2toi1

- `i2toi1(smallint)` → tinyint。

### i4toi1

- `i4toi1(integer)` → tinyint。

### i8toi1

- `i8toi1(bigint)` → tinyint。

### indexbytableint_to_array

- `indexbytableint_to_array(anyindexbytable)` → anyarray。

### int1_bool

- `int1_bool(tinyint)` → boolean。

### int1_bpchar

- `int1_bpchar(tinyint)` → character。

### int1_mul_cash

- `int1_mul_cash(tinyint, money)` → money。

### int1_numeric

- `int1_numeric(tinyint)` → numeric。

### int1_nvarchar2

- `int1_nvarchar2(tinyint)` → nvarchar2。

### int1_text

- `int1_text(tinyint)` → text。

### int1_varchar

- `int1_varchar(tinyint)` → character varying。

### int1up

- `int1up(tinyint)` → tinyint。

### int2_bool

- `int2_bool(smallint)` → boolean。

### int2_bpchar

- `int2_bpchar(smallint)` → character。

### int2_text

- `int2_text(smallint)` → text。

### int2_varchar

- `int2_varchar(smallint)` → character varying。

### int4_bpchar

- `int4_bpchar(integer)` → character。

### int4_text

- `int4_text(integer)` → text。

### int4_varchar

- `int4_varchar(integer)` → character varying。

### int8_bool

- `int8_bool(bigint)` → boolean。

### int8_bpchar

- `int8_bpchar(bigint)` → character。

### int8_text

- `int8_text(bigint)` → text。

### int8_varchar

- `int8_varchar(bigint)` → character varying。

### intervaltonum

- `intervaltonum(interval)` → numeric。

### nesttable_to_array

- `nesttable_to_array(anynesttable)` → anyarray。

### numeric_bpchar

- `numeric_bpchar(numeric)` → character。

### numeric_int1

- `numeric_int1(numeric)` → tinyint。

### numeric_text

- `numeric_text(numeric)` → text。

### numeric_varchar

- `numeric_varchar(numeric)` → character varying。

### numtoday

- `numtoday(numeric)` → timestamp。

### rawtohex

- `rawtohex(string)` → varchar。

### rawtohex2

- `rawtohex2(any)` → text。

### reltime_text

- `reltime_text(reltime)` → text。

### text_date

- `text_date(text)` → date。

### text_float4

- `text_float4(text)` → real。

### text_float8

- `text_float8(text)` → double precision。

### text_int1

- `text_int1(text)` → tinyint。

### text_int2

- `text_int2(text)` → smallint。

### text_int4

- `text_int4(text)` → integer。

### text_int8

- `text_int8(text)` → bigint。

### text_numeric

- `text_numeric(text)` → numeric。

### text_timestamp

- `text_timestamp(text)` → timestamp without time zone。

### time_text

- `time_text(time without time zone)` → text。

### timestamp_text

- `timestamp_text(timestamp without time zone)` → text。

### timestamp_to_smalldatetime

- `timestamp_to_smalldatetime(timestamp without time zone)` → smalldatetime。

### timestamp_varchar

- `timestamp_varchar(timestamp without time zone)` → character varying。

### timestamptz_to_smalldatetime

- `timestamptz_to_smalldatetime(timestamp with time zone)` → smalldatetime。

[华为云 GaussDB 集中式 V2.0-8.x · 函数类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2020.html)
