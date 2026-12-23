# 字符、图形、二进制和 LOB 转换

> 需要将字符、双字节图形、二进制或大对象相互转换，识别 NCHAR 映射、BSON 以外的原始字节时读。

### CHAR

`CHAR(x)`。定长字符表示；字符输入允许指定长度，日期时间输入可指定日期格式。例如 `CHAR('a',3)`。

### VARCHAR / BPCHAR

`VARCHAR(x)`。变长字符串；BPCHAR 是 VARCHAR 的兼容写法。例如 `VARCHAR(42)`。

### GRAPHIC

`GRAPHIC(x)`。定长图形字符串，受数据库编码及操作数类型限制。例如 `GRAPHIC('A')`。

### VARGRAPHIC

`VARGRAPHIC(x)`。变长图形字符串。例如 `VARGRAPHIC('A')`。

### NCHAR

`NCHAR(x)`。国家定长字符串，NCHAR_MAPPING 决定实际字符或图形类型及字符串单位。例如 `NCHAR('A')`。

### NVARCHAR

`NVARCHAR(x)`。国家变长字符串，遵循 NCHAR_MAPPING。例如 `NVARCHAR('A')`。

### CLOB / TO_CLOB

`CLOB(s [, length])`。字符大对象，可指定最大长度。例如 `CLOB('abc')`。

### DBCLOB

`DBCLOB(s [, length])`。双字节字符大对象；受数据库代码集限制。例如 `DBCLOB('abc')`。

### NCLOB / TO_NCLOB

`NCLOB(s)`。国家字符大对象，随 NCHAR_MAPPING 映射至 CLOB 或 DBCLOB。例如 `NCLOB('abc')`。

### BINARY

`BINARY(s [, length])`。定长二进制表示，不足指定长度时填充。例如 `BINARY('AB',4)`。

### VARBINARY

`VARBINARY(s [, length])`。变长二进制字符串。例如 `VARBINARY('AB')`。

### BLOB

`BLOB(s [, length])`。二进制大对象。例如 `BLOB('AB')`。

### LONG_VARCHAR

`LONG_VARCHAR(s)`。转换为旧的长变长字符串类型，已弃用。新查询优先显式转 VARCHAR 或 CLOB。例如 `LONG_VARCHAR('a')`。

### LONG_VARGRAPHIC

`LONG_VARGRAPHIC(s)`。转换为旧的长变长图形类型，已弃用。例如 `LONG_VARGRAPHIC(GRAPHIC('a'))`。

### HEX / RAWTOHEX

`HEX(x)`。将值的字节表示编码为十六进制字符。例如 `HEX(X'4A')`。

### HEXTORAW

`HEXTORAW(hex_text)`。将十六进制字符文本解码成位串。例如 `HEXTORAW('4A')`。

### VARCHAR_BIT_FORMAT

`VARCHAR_BIT_FORMAT(text [, format])`。按字符模板把十六进制字符转换为位串。例如 `VARCHAR_BIT_FORMAT('4A')`。

### VARCHAR_FORMAT_BIT

`VARCHAR_FORMAT_BIT(bit_data [, format])`。把位串按模板显示成十六进制字符。例如 `VARCHAR_FORMAT_BIT(VARCHAR_BIT_FORMAT('4A'))`。

### EMPTY_BLOB

`EMPTY_BLOB()`。构造长度为零的 BLOB；空大对象与 SQL NULL 可区分。例如 `EMPTY_BLOB()`。

### EMPTY_CLOB

`EMPTY_CLOB()`。构造长度为零的 CLOB；空大对象与 SQL NULL 可区分。例如 `EMPTY_CLOB()`。

### EMPTY_DBCLOB

`EMPTY_DBCLOB()`。构造长度为零的 DBCLOB；空大对象与 SQL NULL 可区分。例如 `EMPTY_DBCLOB()`。

### EMPTY_NCLOB

`EMPTY_NCLOB()`。构造长度为零的 NCLOB；空大对象与 SQL NULL 可区分。例如 `EMPTY_NCLOB()`。

### Unicode 数据库与字符串重载

NCHAR、NVARCHAR、NCLOB、TO_NCLOB、EMPTY_NCLOB、NCHR、TO_NCHAR 要求 Unicode 数据库。CHAR/VARCHAR 对整数可直接转换，对十进制或浮点数可传小数分隔符，对字符串可给目标长度，对日期和时间可用 ISO、USA、EUR、JIS、LOCAL 格式标志。例如 `VARCHAR(DATE('2024-02-29'),ISO)`。GRAPHIC/VARGRAPHIC 的字符串长度和日期转换按其代码集、单位与输入类型规则决定。
