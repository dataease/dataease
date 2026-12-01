# GaussDB 字符处理（ascii 至 lpad_s）

> 查找和截取文本、分隔符拆列、按字符或字节计长、正则匹配时读。

对多字节的字段值可同时用 CHAR_LENGTH 和 OCTET_LENGTH。UTF-8 下，文本“沪A”有 2 个字符、4 个字节。

### ascii

- `ascii(string)` → integer。取首字符的数值编码。示例 `ascii('Blue')`。

### ascii2

- `ascii2(string)` → bigint。关联设置 a_format_dev_version, a_format_version。示例 `ascii2('Blue')`。

### asciistr

- `asciistr(string)` → text。关联设置 a_format_dev_version, a_format_version。示例 `asciistr('Blue')`。

### bin

- `bin(number)` → text。含 B 兼容限定条件。返回数值的二进制文本。B 模式下可用 BIN(6) 得到 110。

### bit_length

- `bit_length(string)` → int。返回表示输入所需的位数。示例 `bit_length('Blue')`。

### btrim

- `btrim(string text [, characters text])` → text。从两端移除属于指定字符集合的字符，省略集合时去除空格。

### char_length / character_length

- `char_length(string) 或 character_length(string)` → int。按字符计数。对多字节文本同时看 OCTET_LENGTH 可以区分字符数与字节数。

### chr

- `chr(integer)` → text。关联设置 a_format_dev_version, a_format_version。由字符代码生成字符。
- `chr(cvalue int|bigint)` → text。关联设置 a_format_dev_version, a_format_version。由字符代码生成字符。

### concat

- `concat(str1,str2)` → text。关联设置 sql_compatibility。拼接多个值；CONCAT_WS 的首个实参提供分隔符。

### concat_ws

- `concat_ws(sep text, str"any" [, str"any" [, ...] ])` → text。拼接多个值；CONCAT_WS 的首个实参提供分隔符。

### convert

- `convert(string bytea, src_encoding name, dest_encoding name)` → bytea。
- `convert(expr, USING transcoding_name)` → text。含 B 兼容限定条件。

### convert_from

- `convert_from(string bytea, src_encoding name)` → text。

### convert_to

- `convert_to(string text, dest_encoding name)` → bytea。

### decode

- `decode(string text, format text)` → bytea。

### dump

- `dump(expr[, return_fmt [, start_position [, length ] ] ])` → text。关联设置 a_format_dev_version, a_format_version。

### elt

- `elt(pos,str1,str2,...)` → text。含 B 兼容限定条件。

### encode

- `encode(data bytea, format text)` → text。

### field

- `field(str,str1,str2,str3,...)` → bigint。含 B 兼容限定条件。

### find_in_set

- `find_in_set(text, set)` → int2。
- `find_in_set(str, strlist)` → int。

### format

- `format(formatstr text [, str"any" [, ...] ])` → text。

### initcap

- `initcap(string)` → text。关联设置 a_format_dev_version, a_format_version。把各单词的开头转为大写。示例 `initcap('Blue')`。

### insert

- `insert(str1, pos, len, str2)` 含 B 兼容限定条件。

### instr

- `instr(text,text,int,int)` → int。在文本中定位匹配串，核对起始位置、出现次数以及返回 0 的未命中情况。
- `instr(string,substring[,position,occurrence])` → integer。在文本中定位匹配串，核对起始位置、出现次数以及返回 0 的未命中情况。

### instrb

- `instrb(text,text,int,int)` → int。关联设置 a_format_dev_version, a_format_version。以字节为单位定位匹配串。

### left

- `left(str text, n int)` → text。取最左侧指定个数字符。示例 `left('Blue', 2)`。

### length

- `length(string bytea, encoding name )` → int。查询输入长度，字符与字节口径需按入参和模式区分。示例 `length('Blue')`。
- `length(string)` → integer。关联设置 b_format_dev_version, b_format_version, sql_compatibility。查询输入长度，字符与字节口径需按入参和模式区分。示例 `length('Blue')`。

### lengthb

- `lengthb(text/bpchar)` → int。取字节长度，多字节字符可能贡献多个字节。示例 `lengthb('Blue')`。
- `lengthb(string)` → integer。取字节长度，多字节字符可能贡献多个字节。示例 `lengthb('Blue')`。

### lengthc

- `lengthc(text/bpchar)` → int。查询输入长度，字符与字节口径需按入参和模式区分。示例 `lengthc('Blue')`。

### locate

- `locate(substr, str[, pos])` → int。含 B 兼容限定条件。在文本中定位匹配串，核对起始位置、出现次数以及返回 0 的未命中情况。

### lower

- `lower(string)` → text。转换字符大小写。对语言敏感的输入核对排序规则。示例 `lower('Blue')`。

### lpad

- `lpad(string text, length int [, fill text])` → text。关联设置 a_format_dev_version, a_format_version。在左侧重复填充指定文本直到达到目标长度。

### lpad_s

- `lpad_s(string text, length int [, fill text])` → text。关联设置 a_format_dev_version, a_format_version。在左侧重复填充指定文本直到达到目标长度。

[华为云 GaussDB 集中式 V2.0-8.x · 字符处理函数和操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html)
