# 文本、编码、正则与 XML · UPPER 至 RPAD

> 取前后缀、查子串位置或左右填充时读。UPPER、LEFT、RIGHT、LOCATE、LPAD、RPAD。

## UPPER

`{ UPPER | { UCASE } } ( string )`

将文本转为大写。

示例 `UPPER('De')`。本例返回 `CHARACTER VARYING`，`DE`。

## LEFT

`LEFT(string, int)`

返回开头指定长度的字符。

示例 `LEFT('ABCD',2)`。本例返回 `CHARACTER VARYING`，`AB`。

## RIGHT

`RIGHT(string, int)`

返回末尾指定长度的字符。

示例 `RIGHT('ABCD',2)`。本例返回 `CHARACTER VARYING`，`CD`。

## LOCATE

`LOCATE(needle, text [, start]) | INSTR(text, needle [, start]) | POSITION(needle IN text) | POSITION(needle, text)`

从指定位置查找子串，首位置为一，未找到返回零。INSTR 的前两个参数顺序相反，标准形式写 POSITION(needle IN text)。

示例 `LOCATE('B','ABAB',3)`。本例返回 `INTEGER`，`4`。

## LPAD

`LPAD(string, int[, paddingString])`

左侧补字符直至目标长度，超长文本截断。

示例 `LPAD('42',4,'0')`。本例返回 `CHARACTER VARYING`，`0042`。

## RPAD

`RPAD(string, int[, paddingString])`

右侧补字符直至目标长度。

示例 `RPAD('42',4,'.')`。本例返回 `CHARACTER VARYING`，`42..`。
