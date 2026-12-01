# GaussDB 字符处理（right 至 vsize）

> 查找和截取文本、分隔符拆列、按字符或字节计长、正则匹配时读。

### right

- `right(str text, n int)` → text。取最右侧指定个数字符。示例 `right('Blue', 2)`。

### rpad

- `rpad(string text, length int [, fill text])` → text。关联设置 a_format_dev_version, a_format_version。在右侧填充，目标宽度小于原串时按该长度截断。

### rtrim

- `rtrim(string [, characters])` → text。从指定一端或两端删除指定字符。

### sha / sha1

- `sha(string) / sha1(string)` → text。含 B 兼容限定条件。对值取摘要，用于内容比对。

### sha2

- `sha2(string，hash_length)` → text。含 B 兼容限定条件。对值取摘要，用于内容比对。

### similar_escape

- `similar_escape(pat text, esc text)` → text。

### space

- `space(count)` → text。含 B 兼容限定条件。

### split_part

- `split_part(string text, delimiter text, field int)` → text。按分隔符和从 1 开始的序号取片段。 例如 `split_part('east/north', '/', 2)` 得 north。

### strcmp

- `strcmp(expr1,expr2)` → INTEGER。含 B 兼容限定条件。

### string

- `string || string` → text。
- `string || non-string或non-string || string` → text。
- `string [NOT] LIKE pattern [ESCAPE escape-character]` → Boolean。

### strpos

- `strpos(string, substring)` → int。在文本中定位匹配串，核对起始位置、出现次数以及返回 0 的未命中情况。

### substr

- `substr(text,int)/substr(str FROM pos)` → text。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substr(str FROM pos FOR len)` → text。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substr(bytea,from,count)` → text。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substr(string,from)` → text。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substr(string,from,count)` → text。取指定位置起的一段；另有按正则或模式匹配的重载。

### substrb

- `substrb(text,int,int)` → text。按字节位置截取，多字节输入需检查截断位置。
- `substrb(text,int)` → text。按字节位置截取，多字节输入需检查截断位置。
- `substrb(string,from)` → text。按字节位置截取，多字节输入需检查截断位置。
- `substrb(string,from,count)` → text。按字节位置截取，多字节输入需检查截断位置。

### substring

- `substring(string [from int] [for int])` → text。关联设置 b_format_dev_version, b_format_version。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substring(string, pos, len)` → text。关联设置 b_format_dev_version, b_format_version。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substring(string from pattern)` → text。关联设置 b_format_dev_version, b_format_version, sql_compatibility。取指定位置起的一段；另有按正则或模式匹配的重载。
- `substring(string from pattern for escape)` → text。关联设置 b_format_dev_version, b_format_version, sql_compatibility。取指定位置起的一段；另有按正则或模式匹配的重载。

### substring_index

- `substring_index(str,split,index)` → text。基于分隔符与出现次数返回对应一侧的文本。

### substring_inner

- `substring_inner(string [from int] [for int])` → text。

### to_hex

- `to_hex(number int or bigint)` → text。

### to_multi_byte

- `to_multi_byte(char)` → text。关联设置 a_format_dev_version, a_format_version。

### to_single_byte

- `to_single_byte(char)` → text。关联设置 a_format_dev_version, a_format_version。

### translate

- `translate(string text, from text, to text)` → text。按源字符与目标字符的对应关系逐字符转换。

### trim

- `trim([leading |trailing |both] [characters] from string)` → text。从指定一端或两端删除指定字符。

### unistr

- `unistr(string)` → text。关联设置 a_format_dev_version, a_format_version。

### upper

- `upper(string)` → text。转换字符大小写。对语言敏感的输入核对排序规则。示例 `upper('Blue')`。

### vsize

- `vsize(expr)` → int。关联设置 a_format_dev_version, a_format_version。

[华为云 GaussDB 集中式 V2.0-8.x · 字符处理函数和操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html)
