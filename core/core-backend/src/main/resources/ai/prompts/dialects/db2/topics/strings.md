# 字符串拼接、填充、变换和去空格

> 需要替换文本、清理字符、姓名大小写、定宽编号、重复字符或相似发音时读。

以下 s 为字符列。参数涉及长度或位置时按该函数的字符串单位处理，多字节文字可显式指定支持的 CODEUNITS32、CODEUNITS16 或 OCTETS。

### CONCAT

`CONCAT(a, b)`。连接两个值；也可用双竖线运算符。其中一项 NULL 时结果为 NULL。例如 `CONCAT('a','b')`。

### LOWER / LCASE

`LOWER(s [, locale])`。返回小写文本；提供语言区域时按其规则转换。例如 `LOWER('I','tr_TR')`。

### UPPER / UCASE

`UPPER(s [, locale])`。返回大写文本。例如 `UPPER('abc')`。

### INITCAP

`INITCAP(s)`。把各单词的首字母转为大写，其余字母转小写。例如 `INITCAP('new york')`。

### TRIM

`TRIM([[BOTH | LEADING | TRAILING] [c] FROM] s)`。从指定端去掉给定字符，默认两端空格。例如 `TRIM(BOTH 'x' FROM 'xaxb')`。

### STRIP

`STRIP(s [, direction [, c]])`。从指定端移除连续出现的字符。例如 `STRIP('0012',LEADING,'0')`。

### BTRIM

`BTRIM(s [, chars])`。从两端删除属于 chars 集合的字符。例如 `BTRIM('..data..','.')`。

### LTRIM

`LTRIM(s [, chars])`。移除左端指定字符集中的字符。例如 `LTRIM('0012','0')`。

### RTRIM

`RTRIM(s [, chars])`。移除右端指定字符集中的字符。例如 `RTRIM('a...','.')`。

### LPAD

`LPAD(s, length [, pad])`。左侧填充到目标长度；需要时会截短。例如 `LPAD('7',3,'0')`。

### RPAD

`RPAD(s, length [, pad])`。右侧填充到目标长度。例如 `RPAD('A',3,'.')`。

### SPACE

`SPACE(count)`。生成指定数量空格的字符串。例如 `SPACE(2)`。

### REPEAT

`REPEAT(s, count)`。将字符串重复指定次数。例如 `REPEAT('ab',2)`。

### REPLACE

`REPLACE(s, search [, replacement])`。替换出现的指定子串。例如 `REPLACE('ababa','ba','X')`。

### TRANSLATE

`TRANSLATE(s [, to_chars [, from_chars [, pad]]])`。按字符位置映射 source 到目标字符表；注意目标字符表在前。例如 `TRANSLATE('ab','12','ab')`。

### INSERT

`INSERT(s, start, length, insert_string [, units])`。删除指定片段并插入新字符串，返回编辑后的文本。例如 `INSERT('abcdef',2,3,'X')`。

### OVERLAY

`OVERLAY(s PLACING replacement FROM start [FOR length])`。从指定位置开始用新文本覆盖相应片段。例如 `OVERLAY('abcde' PLACING 'X' FROM 2 FOR 3)`。

### SOUNDEX

`SOUNDEX(s)`。将英文发音近似编码为四字符文本。例如 `SOUNDEX('Smith')`。

### DIFFERENCE

`DIFFERENCE(a, b)`。比较两个 SOUNDEX 值，整数 0 到 4，较大者更接近。例如 `DIFFERENCE('Smith','Smyth')`。

### QUOTE_IDENT

`QUOTE_IDENT(s)`。生成可作 SQL 标识符的文本，按需双引号包围并转义。例如 `QUOTE_IDENT('Order Date')`。

### QUOTE_LITERAL

`QUOTE_LITERAL(s)`。生成可作 SQL 字符串常量的文本，转义单引号。例如 `QUOTE_LITERAL('O''Neil')`。
