# 查询表达式与运算符 · Simple case 至 Bracketed comment

> 选择条件分支、显式转型或书写查询注释时读。Simple case、Searched case、Cast specification、Cipher、Comment、Bracketed comment。

## Simple case

`CASE expression { WHEN { expression | conditionRightHandSide } [,...] THEN expression } [...] [ ELSE expression ] END`

对同一输入逐个匹配 WHEN 项，同一分支可列多个候选值。

示例 `CASE 2 WHEN 1 THEN 'a' WHEN 2,3 THEN 'b' END`。本例返回 `CHARACTER VARYING`，`b`。

## Searched case

`CASE { WHEN expression THEN expression } [...] [ ELSE expression ] END`

按先后判断条件，取第一个为真的分支。分支值应有公共类型。

示例 `CASE WHEN 4>3 THEN 'high' ELSE 'low' END`。本例返回 `CHARACTER VARYING`，`high`。

## Cast specification

`CAST(value AS dataTypeOrDomain [ FORMAT templateString ])`

按目标声明显式转换。日期时间可指定 FORMAT 模板，不合法的输入可能抛出转换异常。 简写 `'42'::INTEGER` 返回 42。

示例 `CAST('42.50' AS DECIMAL(8,2))`。本例返回 `DECIMAL`，`42.50`。

## Cipher

`AES`

AES 是内置的块加密算法名称，应用于加解密函数的算法参数。

示例 `RAWTOHEX(ENCRYPT('AES',X'01',X'02'))`。本例返回 `CHARACTER VARYING`，`70fd972272eb074c25249ae29444ee75`。

## Comment

`bracketedComment | -- anythingUntilEndOfLine | // anythingUntilEndOfLine`

块注释或行注释由解析器跳过。行注释延续到行尾。

示例 `SELECT 1 /* note */ + 2`。本例返回 `INTEGER`，`3`。

## Bracketed comment

`/* [ [ bracketedComment ] [ anythingUntilCommentStartOrEnd ] [...] ] */`

块注释可嵌套，闭合全部层级后继续解析表达式。

示例 `SELECT /* outer /* inner */ end */ 7`。本例返回 `INTEGER`，`7`。
