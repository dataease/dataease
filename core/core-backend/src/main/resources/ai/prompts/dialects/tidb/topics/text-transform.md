# 剪裁、拼接、替换、填充与大小写

> 提取子串、按分隔符取值、拼接文本，或计算字符串位置时读。

{{shared:mysql/text-transform}}

- `TRANSLATE(s,from_chars,to_chars)` 按字符位置映射替换。来源串中超出目标长度的字符从结果删除。
  `SELECT TRANSLATE('abcab','ab','X')` 得 'XcX'。
