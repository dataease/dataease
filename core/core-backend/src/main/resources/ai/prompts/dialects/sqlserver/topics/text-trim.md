# 字符串编码、长度和搜索替换（TRIM 至 UPPER）

> 字符长度、查找、模式匹配、编码、拼接、截断或拆分文本。

```sql
SELECT LEN(N'abc ') AS len_no_trailing,
       DATALENGTH(N'abc ') AS byte_length,
       CHARINDEX(N'b',N'abc') AS position_b
```

结果为 3、8、2。字符位置从 1 开始，比较受排序规则影响。

## TRIM

`TRIM ( [ characters FROM ] string )`

`TRIM ( [ LEADING | TRAILING | BOTH ] [characters FROM ] string )`

裁去首尾字符。默认空格。2022 的位置关键字及 LTRIM/RTRIM 字符集合参数要求兼容级别 160。 示例 `TRIM(N'  ab  ')`。

## UNICODE

`UNICODE ( 'ncharacter_expression' )`

UNICODE 取首个 Unicode 字符码位。NCHAR 返回对应字符。补充字符依赖 SC 排序规则。 示例 `UNICODE(N'A')`。

## UPPER

`UPPER ( character_expression )`

按输入排序规则转换大小写。 示例 `UPPER(N'aBc')`。
