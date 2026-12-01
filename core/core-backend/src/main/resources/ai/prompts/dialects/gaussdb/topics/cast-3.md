# GaussDB 类型转换（to_nchar 至 varchar_timestamp）

> 格式化金额或日期、解析文本、强制类型转换时读。

### to_nchar

- `to_nchar(numeric, text)` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(string)` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(timestamp, text)` → text。按模板生成字符结果，先区分时间与数值重载。

### to_number

- `to_number(expr [, fmt])` → number。用数值格式解析文本；货币符号、小数点等依赖模板。
- `to_number(text, text)` → numeric。用数值格式解析文本；货币符号、小数点等依赖模板。
- `to_number(expr [DEFAULT return_value ON CONVERSION ERROR [, fmt]])` → numeric。关联设置 a_format_dev_version, a_format_version。用数值格式解析文本；货币符号、小数点等依赖模板。

### to_numeric

- `to_numeric(character varying)` → numeric。

### to_nvarchar2

- `to_nvarchar2(numeric)` → nvarchar2。

### to_text

- `to_text(smallint)` → text。

### to_timestamp

- `to_timestamp(double precision)` → timestamp with time zone。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。
- `to_timestamp(string [,fmt])` → timestamp without time zone。关联设置 a_format_dev_version, a_format_version。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。
- `to_timestamp(text [DEFAULT return_value ON CONVERSION ERROR [, fmt]])` → timestamp without time zone。关联设置 a_format_dev_version, a_format_version。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。
- `to_timestamp(text, text)` → timestamp。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。

### to_timestamp_tz

- `to_timestamp_tz(string [DEFAULT return_value ON CONVERSION ERROR] [,fmt])` → timestamp with time zone。关联设置 a_format_dev_version, a_format_version。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。
- `to_timestamp_tz(string [DEFAULT return_value ON CONVERSION ERROR], fmt, nlsparam)` → timestamp with time zone。关联设置 a_format_dev_version, a_format_version。解析时间值；区分字符串模板、绝对时间、时区以及格式错误的处理。

### to_ts

- `to_ts(character varying)` → timestamp without time zone。

### to_varchar2

- `to_varchar2(timestamp without time zone)` → character varying。

### to_yminterval

- `to_yminterval(text)` → interval。关联设置 a_format_dev_version, a_format_version。

### treat

- `treat(expr AS [JSON | REF] schema.type)`

### varchar2_to_smlldatetime

- `varchar2_to_smlldatetime(character varying)` → smalldatetime。

### varchar_date

- `varchar_date(character varying)` → date。

### varchar_float4

- `varchar_float4(character varying)` → real。

### varchar_float8

- `varchar_float8(character varying)` → double precision。

### varchar_int4

- `varchar_int4(character varying)` → integer。

### varchar_int8

- `varchar_int8(character varying)` → bigint。

### varchar_numeric

- `varchar_numeric(character varying)` → numeric。

### varchar_timestamp

- `varchar_timestamp(character varying)` → timestamp without time zone。

[华为云 GaussDB 集中式 V2.0-8.x · 函数类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2020.html)
