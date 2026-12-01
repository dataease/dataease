# 文本、编码、正则与 XML · LTRIM 至 REGEXP_LIKE

> 去首尾空格、指定字符或使用正则替换和匹配时读。LTRIM、RTRIM、BTRIM、TRIM、REGEXP_REPLACE、REGEXP_LIKE。

## LTRIM

`LTRIM(string [, charactersToTrimString])`

剔除开头的空格。可指定要剔除的字符集合。

示例 `LTRIM('  abc ')`。本例返回 `CHARACTER VARYING`，`abc `。

## RTRIM

`RTRIM(string [, charactersToTrimString])`

剔除末尾的空格。可指定字符集合。

示例 `RTRIM(' abc  ')`。本例返回 `CHARACTER VARYING`，` abc`。

## BTRIM

`BTRIM(string [, charactersToTrimString])`

同时从两端剔除指定集合中的字符。

示例 `BTRIM('xyABCyx','xy')`。本例返回 `CHARACTER VARYING`，`ABC`。

## TRIM

`TRIM ( [ [ LEADING | TRAILING | BOTH ] [ characterToTrimString ] FROM ] string )`

按 LEADING、TRAILING、BOTH 去掉指定边上的单一字符，省略时双端去空格。

示例 `TRIM(BOTH 'x' FROM 'xxABx')`。本例返回 `CHARACTER VARYING`，`AB`。

## REGEXP_REPLACE

`REGEXP_REPLACE(inputString, regexString, replacementString [, flagsString])`

按正则表达式替换匹配内容，flags 控制大小写和多行等行为。 此模式的替换串用反斜杠指定捕获组。

示例 `REGEXP_REPLACE('id42','[0-9]+','N')`。本例返回 `CHARACTER VARYING`，`idN`。

## REGEXP_LIKE

`REGEXP_LIKE(inputString, regexString [, flagsString])`

判断文本内是否有匹配正则的子串。

示例 `REGEXP_LIKE('ab42','[0-9]+')`。本例返回 `BOOLEAN`，`TRUE`。
