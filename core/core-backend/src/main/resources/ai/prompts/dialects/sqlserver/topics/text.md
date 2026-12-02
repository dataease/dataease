# 字符串编码、长度和搜索替换（ASCII 至 TRANSLATE）

> 字符长度、查找、模式匹配、编码、拼接、截断或拆分文本。

```sql
SELECT LEN(N'abc ') AS len_no_trailing,
       DATALENGTH(N'abc ') AS byte_length,
       CHARINDEX(N'b',N'abc') AS position_b
```

结果为 3、8、2。字符位置从 1 开始，比较受排序规则影响。

## ASCII

`ASCII ( character_expression )`

ASCII 读取首个非 Unicode 字符的编码，CHAR 把单字节码转为字符。 示例 `ASCII(N'A')`。

## CHAR

`CHAR ( integer_expression )`

ASCII 读取首个非 Unicode 字符的编码，CHAR 把单字节码转为字符。 示例 `CHAR(65)`。

## CHARINDEX

`CHARINDEX ( expressionToFind , expressionToSearch [ , start_location ] )`

分别按字串与 LIKE 模式查找首个位置，无匹配返回 0，长值可返回 bigint。 示例 `CHARINDEX(N'b', N'abc', 1)`。

## COLLATIONPROPERTY

`COLLATIONPROPERTY( collation_name , property )`

读取排序规则属性（sql_variant）或旧 SQL 排序规则的三级比较权重（varbinary）。 示例 `COLLATIONPROPERTY(N'Latin1_General_CI_AS', N'CodePage')`。

## TERTIARY_WEIGHTS

`TERTIARY_WEIGHTS( non_Unicode_character_string_expression )`

读取排序规则属性（sql_variant）或旧 SQL 排序规则的三级比较权重（varbinary）。

## CONCAT

`CONCAT ( argument1 , argument2 [ , argumentN ] ... )`

CONCAT 将 NULL 当作空串。CONCAT_WS 跳过 NULL 值并保留非 NULL 之间的分隔符。 示例 `CONCAT(N'a', NULL, N'b')`。

## CONCAT_WS

`CONCAT_WS ( separator , argument1 , argument2 [ , argumentN ] ... )`

CONCAT 将 NULL 当作空串。CONCAT_WS 跳过 NULL 值并保留非 NULL 之间的分隔符。 示例 `CONCAT_WS(N'/', N'a', NULL, N'b')`。

## DATALENGTH

`DATALENGTH ( expression )`

DATALENGTH 返回占用字节数并计尾部空格，LEN 返回字符数但去尾部空格。 示例 `DATALENGTH(N'ab ')`。

## DIFFERENCE

`DIFFERENCE ( character_expression , character_expression )`

SOUNDEX 生成四字符近似发音码。DIFFERENCE 比较编码返回 0 到 4。 示例 `DIFFERENCE(N'Lee', N'Lea')`。

## FORMAT

`FORMAT( value , format [ , culture ] )`

按 .NET 格式与可选 culture 返回 nvarchar，依赖 CLR。固定日期输出可用 CONVERT。 示例 `FORMAT(CAST('20250304' AS date), N'yyyy-MM', N'en-US')`。

## FORMATMESSAGE

`FORMATMESSAGE ( { msg_number | ' msg_string ' | @msg_variable} , [ param_value [ ,...n ] ] )`

按已注册消息或格式字符串替换参数，返回 nvarchar。 示例 `FORMATMESSAGE(N'count=%d', 7)`。

## LEFT

`LEFT ( character_expression , integer_expression )`

从左、从右或从指定位置取子串。2022 的 SUBSTRING 需要 length，负长度报错。 示例 `LEFT(N'abcdef', 3)`。

## LEN

`LEN ( string_expression )`

DATALENGTH 返回占用字节数并计尾部空格，LEN 返回字符数但去尾部空格。 示例 `LEN(N'ab ')`。

## LOWER

`LOWER ( character_expression )`

按输入排序规则转换大小写。 示例 `LOWER(N'aBc')`。

## LTRIM

`LTRIM(character_expression [, characters])`

裁去首尾字符。默认空格。2022 的位置关键字及 LTRIM/RTRIM 字符集合参数要求兼容级别 160。 示例 `LTRIM(N'  ab  ')`。

## NCHAR

`NCHAR ( integer_expression )`

UNICODE 取首个 Unicode 字符码位。NCHAR 返回对应字符。补充字符依赖 SC 排序规则。 示例 `NCHAR(65)`。

## PATINDEX

`PATINDEX ( '%pattern%' , expression )`

分别按字串与 LIKE 模式查找首个位置，无匹配返回 0，长值可返回 bigint。 示例 `PATINDEX(N'%b%', N'abc')`。

## REPLACE

`REPLACE ( string_expression , string_pattern , string_replacement )`

REPLACE 替换子串，TRANSLATE 从 2017 起按对应字符一对一转换。 示例 `REPLACE(N'east-01', N'east', N'west')`。

## REPLICATE

`REPLICATE ( string_expression , integer_expression )`

按次数重复字符串或生成空格。负数产生 NULL。 示例 `REPLICATE(N'ab', 3)`。

## REVERSE

`REVERSE ( string_expression )`

字符顺序逆转。 示例 `REVERSE(N'abc')`。

## RIGHT

`RIGHT ( character_expression , integer_expression )`

从左、从右或从指定位置取子串。2022 的 SUBSTRING 需要 length，负长度报错。 示例 `RIGHT(N'abcdef', 3)`。

## RTRIM

`RTRIM(character_expression [, characters])`

裁去首尾字符。默认空格。2022 的位置关键字及 LTRIM/RTRIM 字符集合参数要求兼容级别 160。 示例 `RTRIM(N'  ab  ')`。

## SOUNDEX

`SOUNDEX ( character_expression )`

SOUNDEX 生成四字符近似发音码。DIFFERENCE 比较编码返回 0 到 4。 示例 `SOUNDEX(N'Lee')`。

## SPACE

`SPACE ( integer_expression )`

按次数重复字符串或生成空格。负数产生 NULL。 示例 `SPACE(2)`。

## STR

`STR ( float_expression [ , length [ , decimal ] ] )`

按长度、小数位把数字右对齐成 varchar。宽度不足时结果为星号。 示例 `STR(12.45, 6, 1)`。

## STRING_ESCAPE

`STRING_ESCAPE( text , type )`

type 为 'json'，返回转义的 nvarchar(max) 文本，适用于 JSON 字符串内容。 示例 `STRING_ESCAPE(N'a"b', 'json')`。

## STRING_SPLIT

`STRING_SPLIT ( string , separator [ , enable_ordinal ] )`

表值函数按单一分隔字符返回 value。兼容级别至少 130，2022 第三参数常量 1 增加 bigint ordinal。结果需 ORDER BY ordinal 才保证顺序。

## STUFF

`STUFF ( character_expression , start , length , replace_with_expression )`

在 start 位置移除 length 个字符再插入替换串。 示例 `STUFF(N'abc', 2, 1, N'!!')`。

## SUBSTRING

`SUBSTRING ( expression , start , length )`

从左、从右或从指定位置取子串。2022 的 SUBSTRING 需要 length，负长度报错。 示例 `SUBSTRING(N'abcdef', 2, 3)`。

## TRANSLATE

`TRANSLATE ( inputString, characters, translations )`

REPLACE 替换子串，TRANSLATE 从 2017 起按对应字符一对一转换。 示例 `TRANSLATE(N'123', N'12', N'ab')`。
