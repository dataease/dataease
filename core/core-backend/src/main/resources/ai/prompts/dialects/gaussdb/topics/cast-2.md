# GaussDB 类型转换（timestampzone_text 至 to_nchar）

> 格式化金额或日期、解析文本、强制类型转换时读。

### timestampzone_text

- `timestampzone_text(timestamp with time zone)` → text。

### timetz_text

- `timetz_text(time with time zone)` → text。

### to_bigint

- `to_bigint(varchar)` → bigint。

### to_binary_double

- `to_binary_double(expr)` → float8。关联设置 a_format_dev_version, a_format_version。
- `to_binary_double(expr, fmt)` → float8。关联设置 a_format_dev_version, a_format_version。
- `to_binary_double(expr DEFAULT return_value ON CONVERSION ERROR)` → float8。关联设置 a_format_dev_version, a_format_version。
- `to_binary_double(expr DEFAULT return_value ON CONVERSION ERROR, fmt)` → float8。关联设置 a_format_dev_version, a_format_version。

### to_binary_float

- `to_binary_float(expr)` → float4。关联设置 a_format_dev_version, a_format_version。
- `to_binary_float(expr, fmt)` → float4。关联设置 a_format_dev_version, a_format_version。
- `to_binary_float(expr DEFAULT return_value ON CONVERSION ERROR)` → float4。关联设置 a_format_dev_version, a_format_version。
- `to_binary_float(expr DEFAULT return_value ON CONVERSION ERROR, fmt)` → float4。关联设置 a_format_dev_version, a_format_version。

### to_blob

- `to_blob(raw)` → blob。关联设置 a_format_dev_version, a_format_version。

### to_char

- `to_char(datetime/interval [, fmt])` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(double precision/real, text)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(numeric/smallint/integer/bigint/double precision/real[, fmt])` → text。关联设置 a_format_dev_version, a_format_version。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(interval, text)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(integer, text)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(set)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(numeric, text)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(string)` → text。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。
- `to_char(timestamp, text)` → text。关联设置 a_format_dev_version, a_format_version。用格式模板输出文本。 例如 `TO_CHAR(TIMESTAMP '2024-10-03','YYYY-MM')` 得到 2024-10。

### to_clob

- `to_clob(char/nchar/varchar/varchar2/nvarchar/nvarchar2/text/raw)` → clob。

### to_date

- `to_date(text)` → timestamp without time zone。关联设置 a_format_dev_version, a_format_version。从字符串生成日期值。 例如 `TO_DATE('2024-10-03','YYYY-MM-DD')` 显式指定年、月、日顺序。
- `to_date(text, text)` → timestamp without time zone。从字符串生成日期值。 例如 `TO_DATE('2024-10-03','YYYY-MM-DD')` 显式指定年、月、日顺序。
- `to_date(text [DEFAULT return_value ON CONVERSION ERROR [, fmt]])` → timestamp without time zone。关联设置 a_format_dev_version, a_format_version。从字符串生成日期值。 例如 `TO_DATE('2024-10-03','YYYY-MM-DD')` 显式指定年、月、日顺序。

### to_dsinterval

- `to_dsinterval(text)` → interval。关联设置 a_format_dev_version, a_format_version。

### to_integer

- `to_integer(character varying)` → integer。

### to_interval

- `to_interval(character varying)` → interval。

### to_nchar

- `to_nchar (datetime/interval [, fmt])` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(double precision/real, text)` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(numeric/smallint/integer/bigint/double precision/real[, fmt])` → text。关联设置 a_format_dev_version, a_format_version, sql_compatibility。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(interval, text)` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(integer, text)` → text。按模板生成字符结果，先区分时间与数值重载。
- `to_nchar(set)` → text。按模板生成字符结果，先区分时间与数值重载。

[华为云 GaussDB 集中式 V2.0-8.x · 函数类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2020.html)
