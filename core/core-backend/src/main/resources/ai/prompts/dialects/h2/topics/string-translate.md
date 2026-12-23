# 文本、编码、正则与 XML · TRANSLATE

> 按字符映射替换或删除文本字符时读。TRANSLATE。

## TRANSLATE

`TRANSLATE(value, searchString, replacementString)`

按字符位置映射，源集合中没有对应替换的字符会被删除。

示例 `TRANSLATE('abc','bc','XY')`。本例返回 `CHARACTER VARYING`，`aXY`。
