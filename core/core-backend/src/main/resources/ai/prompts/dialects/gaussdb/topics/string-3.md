# GaussDB 字符处理（right 至 vsize）

> 做字符串截取、按分隔符拆列、比较字符位置与字节位置时读。

直连优先使用 PostgreSQL 表达式，按字符截取可用 `SUBSTRING('沪A' FROM 2 FOR 1)` 得 A。
需要字节偏移时再区分输入编码和 SUBSTRB 的模式条件。计算字段可用 `SUBSTRING([工单代码], 1, 2)` 绑定文本字段。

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

- `strpos(string, substring)` → int。返回首次出现的字符位置，从 1 起计，未命中返回 0。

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
