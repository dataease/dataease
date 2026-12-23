# 文本、编码、正则与 XML · CONCAT_WS 至 LOWER

> 按分隔符拼接、比较发音、转十六进制或替换片段时读。CONCAT_WS、DIFFERENCE、HEXTORAW、RAWTOHEX、INSERT、LOWER。

## CONCAT_WS

`CONCAT_WS(separatorString, string, string [,...])`

用首参分隔其余非空值。

示例 `CONCAT_WS('/', 'A', NULL, 'C')`。本例返回 `CHARACTER VARYING`，`A/C`。

## DIFFERENCE

`DIFFERENCE(string, string)`

比较 Soundex 编码，返回 0 至 4 的相似度。

示例 `DIFFERENCE('Miller','Millar')`。本例返回 `INTEGER`，`4`。

## HEXTORAW

`HEXTORAW(string)`

把十六进制表示还原为字符。常规模式每四个十六进制位表示一个代码单元。

示例 `HEXTORAW('00410042')`。本例返回 `CHARACTER VARYING`，`AB`。

## RAWTOHEX

`RAWTOHEX({string|bytes})`

把二进制或文本编码成十六进制字符串。

示例 `RAWTOHEX(X'0A1F')`。本例返回 `CHARACTER VARYING`，`0a1f`。

## INSERT Function

`INSERT(originalString, startInt, lengthInt, addString)`

从一开始计数的指定位置替换指定长度。这里是字符串函数。

示例 `INSERT('ABCD',2,2,'xy')`。本例返回 `CHARACTER VARYING`，`AxyD`。

## LOWER

`{ LOWER | { LCASE } } ( string )`

将文本转为小写。

示例 `LOWER('De')`。本例返回 `CHARACTER VARYING`，`de`。
