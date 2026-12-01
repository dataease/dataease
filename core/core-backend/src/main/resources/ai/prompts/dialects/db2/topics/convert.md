# 类型转换、日期解析与数值格式

> 需要控制数值精度、识别格式模板、显式转换时间戳或展示金额时读。

显式类型可用 CAST(expr AS type)。转换失败与 SQL NULL 的含义不同；先验证源字符串的格式。数值转换成整数会向零截断。

### SMALLINT / INT2

`SMALLINT(x)`。转换为 16 位有符号整数，输入必须在可表示范围内。例如 `SMALLINT(3.9)`。

### INTEGER / INT / INT4

`INTEGER(x)`。转换为 32 位有符号整数；DATE 与 TIME 的整数编码各有规则。例如 `INTEGER('27')`。

### BIGINT / INT8

`BIGINT(x)`。转换为 64 位有符号整数。例如 `BIGINT('3000000000')`。

### DECIMAL / DEC / NUMERIC

`DECIMAL(x [, precision [, scale]])`。指定十进制定点结果的总位数与小数位数。例如 `DECIMAL(12.345,7,2)`。

### DECFLOAT

`DECFLOAT(x [, precision])`。十进制浮点值，精度 16 或 34。例如 `DECFLOAT('1.2',34)`。

### REAL / FLOAT4

`REAL(x)`。转换成单精度浮点。例如 `REAL(12)`。

### DOUBLE_PRECISION / DOUBLE / FLOAT / FLOAT8

`DOUBLE_PRECISION(x)`。转换成双精度浮点。例如 `DOUBLE('12.5')`。

### BOOLEAN

`BOOLEAN(x)`。将受支持的数字或字符串转换为布尔值。例如 `BOOLEAN(0)`。

### DATE

`DATE(x)`。转换为 DATE，日期时间输入丢弃时间。例如 `DATE('2024-02-29')`。

### TIME

`TIME(x)`。提取或解析 TIME。例如 `TIME('13:25:00')`。

### TIMESTAMP / DATETIME

`TIMESTAMP(x)`。解析时间戳；TIMESTAMP(date_expr,time_expr) 可拼合日期和时间。例如 `TIMESTAMP(DATE('2024-01-01'),TIME('12:00:00'))`。

### TIMESTAMP_ISO

`TIMESTAMP_ISO(x)`。将日期、时间或其有效文本等转换成时间戳。例如 `TIMESTAMP_ISO(DATE('2024-02-01'))`。

### TIMESTAMP_FORMAT / TO_DATE

`TIMESTAMP_FORMAT(text, fmt [, precision])`。按格式将文本解析为 TIMESTAMP，TO_DATE 也返回时间戳。例如 `TIMESTAMP_FORMAT('20240102','YYYYMMDD')`。

### TO_TIMESTAMP

`TO_TIMESTAMP(text, fmt)`。按格式解析文本为 TIMESTAMP，缺省小数秒精度 12。例如 `TO_TIMESTAMP('2024-01-02','YYYY-MM-DD')`。

### VARCHAR_FORMAT / TO_CHAR

`VARCHAR_FORMAT(value, fmt [, locale])`。依模板将日期时间或数值转换成字符串。例如 `VARCHAR_FORMAT(DATE('2024-01-02'),'YYYY-MM')`。

### TO_NCHAR

`TO_NCHAR(value, fmt [, locale])`。把格式化结果返回为国家字符表示。例如 `TO_NCHAR(DATE('2024-01-02'),'YYYYMM')`。

### DECFLOAT_FORMAT / TO_NUMBER

`DECFLOAT_FORMAT(text, fmt)`。按数值模板解析为 DECFLOAT(34)。例如 `DECFLOAT_FORMAT('12.34','99.99')`。

### DIGITS

`DIGITS(x)`。返回定长数字文本，覆盖输入类型精度，忽略符号和小数点。例如 `DIGITS(DECIMAL(-1.23,5,2))`。

### TO_HEX

`TO_HEX(number)`。将数字转换成十六进制文本。例如 `TO_HEX(255)`。

### 重载与日期文本歧义

`DECIMAL(text,p,s,decimal_character)` 可指定文本里的小数分隔符，例如 `DECIMAL('12,34',5,2,',')`。DECFLOAT 也有从文本解析并指定十进制符号的重载。BIGINT 对日期时间、INTEGER 对日期或时间有专门编码规则；要计算经过时间，使用日期或时间戳差函数。

`TIMESTAMP(ts,precision)` 调整时间戳的小数秒精度。`TIMESTAMP_FORMAT(text,fmt,precision,locale)` 可同时指定精度与语言区域。只提供年月日时仍产生时间戳，按 DATE 分组可显式取 DATE(...)。缺失年月字段的模板可能使用当前年月，业务日期优先提供完整年、月、日。
