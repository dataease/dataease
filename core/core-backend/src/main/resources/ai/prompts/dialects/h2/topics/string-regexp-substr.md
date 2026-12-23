# 文本、编码、正则与 XML · REGEXP_SUBSTR 至 STRINGDECODE

> 提取第 N 次正则匹配、重复或替换文本时读。REGEXP_SUBSTR、REPEAT、REPLACE、SOUNDEX、SPACE、STRINGDECODE。

## REGEXP_SUBSTR

`REGEXP_SUBSTR(inputString, regexString [, positionInt, occurrenceInt, flagsString, groupInt])`

从指定起点返回第几次匹配，可指定分组，无匹配返回 NULL。

示例 `REGEXP_SUBSTR('x42x71','[0-9]+',1,2)`。本例返回 `CHARACTER VARYING`，`71`。

## REPEAT

`REPEAT(string, int)`

重复文本指定次数。

示例 `REPEAT('ab',3)`。本例返回 `CHARACTER VARYING`，`ababab`。

## REPLACE

`REPLACE(string, searchString [, replacementString])`

替换每个普通子串。省略替换串会删去匹配。

示例 `REPLACE('axbxc','x','-')`。本例返回 `CHARACTER VARYING`，`a-b-c`。

## SOUNDEX

`SOUNDEX(string)`

生成近似英语发音的 Soundex 编码。

示例 `SOUNDEX('Miller')`。本例返回 `CHARACTER VARYING`，`M460`。

## SPACE

`SPACE(int)`

产生指定数量的空格。

示例 `SPACE(3)`。本例返回 `CHARACTER VARYING`，3 个空格。

## STRINGDECODE

`STRINGDECODE(string)`

对反斜线转义进行解码，例如把反斜线加 t 转换为制表符。

示例 `STRINGDECODE('a\tb')`。本例返回 `CHARACTER VARYING`，`a\tb`。
