# 文本、编码、正则与 XML · XMLNODE 至 TO_CHAR

> 构造 XML 节点、注释或格式化数值与日期时读。XMLNODE、XMLCOMMENT、XMLCDATA、XMLSTARTDOC、XMLTEXT、TO_CHAR。

## XMLNODE

`XMLNODE(elementString [, attributesString [, contentString [, indentBoolean]]])`

构造命名 XML 元素，可带属性、内容和缩进选项。

示例 `XMLNODE('row',NULL,'42',FALSE)`。本例返回 `CHARACTER VARYING`，`<row>42</row>\n`。

## XMLCOMMENT

`XMLCOMMENT(commentString)`

构造 XML 注释。

示例 `XMLCOMMENT('sample')`。本例返回 `CHARACTER VARYING`，`<!-- sample -->\n`。

## XMLCDATA

`XMLCDATA(valueString)`

把文本包为 XML CDATA，处理不能直接包裹的终止标记。

示例 `XMLCDATA('a<b')`。本例返回 `CHARACTER VARYING`，`<![CDATA[a<b]]>`。

## XMLSTARTDOC

`XMLSTARTDOC()`

产生 XML 文档声明。

示例 `XMLSTARTDOC()`。本例返回 `CHARACTER VARYING`，`<?xml version="1.0"?>\n`。

## XMLTEXT

`XMLTEXT(valueString [, escapeNewlineBoolean])`

对文本中的 XML 特殊字符转义。

示例 `XMLTEXT('<sale>')`。本例返回 `CHARACTER VARYING`，`&lt;sale&gt;`。

## TO_CHAR

`TO_CHAR(value [, formatString[, nlsParamString]])`

按照格式模型输出数值或日期的文本。

示例 `TO_CHAR(12.3,'FM99.0')`。本例返回 `CHARACTER VARYING`，`12.3`。
