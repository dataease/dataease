# 文本长度、位置、截取和编码单位

> 需要按字符或字节查找、区分 SQL 函数的参数顺序、处理补充平面字符或截取子串时读。

查找位置通常从 1 开始，未找到返回 0。OCTETS 数字节，CODEUNITS16 数 UTF-16 代码单元，CODEUNITS32 数 UTF-32 代码单元，同一个表情符号的计数可不同。

### CHARACTER_LENGTH / CHAR_LENGTH

`CHARACTER_LENGTH(s [USING units])`。返回字符串在所选单位中的长度。例如 `CHARACTER_LENGTH('abc' USING CODEUNITS32)`。

### LENGTH

`LENGTH(s [, units])`。求输入的长度，文本默认单位取决于声明，其他类型按其存储表示处理。例如 `LENGTH('abc',OCTETS)`。

### LENGTH2

`LENGTH2(s)`。文本的 UTF-16 代码单元数。例如 `LENGTH2('abc')`。

### LENGTH4

`LENGTH4(s)`。文本的 UTF-32 代码单元数。例如 `LENGTH4('abc')`。

### LENGTHB / OCTET_LENGTH

`LENGTHB(s)`。文本字节数，受实际编码影响。例如 `OCTET_LENGTH('abc')`。

### LEFT / STRLEFT

`LEFT(s, n [, units])`。从左端取指定长度的文本。例如 `LEFT('abc',2)`。

### RIGHT / STRRIGHT

`RIGHT(s, n [, units])`。从右端取指定长度的文本。例如 `RIGHT('abc',2)`。

### SUBSTR

`SUBSTR(s, start [, length [, units]])`。从指定位置起取字符串片段。例如 `SUBSTR('abcd',2,2)`。

### SUBSTRING

`SUBSTRING(s FROM start [FOR length] [USING units])`。返回指定片段，可用 SQL 标准形式。例如 `SUBSTRING('abcd' FROM 2 FOR 2)`。

### SUBSTR2

`SUBSTR2(s, start [, length])`。按 UTF-16 单元截取。例如 `SUBSTR2('abcd',2,2)`。

### SUBSTR4

`SUBSTR4(s, start [, length])`。按 UTF-32 单元截取。例如 `SUBSTR4('abcd',2,2)`。

### SUBSTRB

`SUBSTRB(s, start [, length])`。按字节截取，跨编码边界时需核对字符有效性。例如 `SUBSTRB('abcd',2,2)`。

### LOCATE

`LOCATE(needle, s [, start [, units]])`。查找第一次匹配的位置，搜索词在前。例如 `LOCATE('bc','abcd')`。

### LOCATE_IN_STRING / INSTR

`LOCATE_IN_STRING(s, needle [, start [, occurrence [, units]]])`。从起点查找指定次数的匹配，待搜索文本在前。例如 `INSTR('abb','b',1,2)`。

### INSTR2

`INSTR2(s, needle [, start [, occurrence]])`。以 UTF-16 单元返回匹配位置。例如 `INSTR2('abc','b')`。

### INSTR4

`INSTR4(s, needle [, start [, occurrence]])`。以 UTF-32 单元返回匹配位置。例如 `INSTR4('abc','b')`。

### INSTRB

`INSTRB(s, needle [, start [, occurrence]])`。以字节返回匹配位置。例如 `INSTRB('abc','b')`。

### POSITION

`POSITION(needle IN s [USING units])`。子串首个位置。例如 `POSITION('b' IN 'abc')`。

### POSSTR / STRPOS

`POSSTR(s, needle)`。查找子串首个位置，先传被搜索的文本。例如 `POSSTR('abc','b')`。
