# 大小写无关 ILIKE、RE2 正则与检索

> 忽略大小写、匹配订单编码、截取首个数字串、替换模式或判断全文检索条件时读。

TiDB 的 ILIKE 明确忽略大小写。`SELECT 'Order-01' ILIKE 'order-%', 'a_b' LIKE 'a!_b' ESCAPE '!'` 得 1、1。
TiDB 使用 RE2，可用字符类、重复、分组和锚点，选项 s 允许点号匹配换行。模式不支持回溯引用或前后查找。

{{shared:mysql/pattern-search}}

SOUNDEX、SOUNDS LIKE 在本基线不可用。自建 8.5 常规发行版的 MATCH(...) AGAINST(...) 与 FULLTEXT 索引无法用于全文排名；部分 TiDB Cloud Starter 区域的全文检索是单独部署能力。普通文本检索可先用 LIKE、ILIKE 或 REGEXP。

TiDB 的正则替换可引用编号 0 至 9 的捕获组，替换字符串使用反斜杠编号，还需考虑 SQL 字面量的反斜杠转义。云端有指定全文功能和对应索引的部署还提供 FTS_MATCH_WORD(query_text,indexed_column)，按分词匹配并返回相关性分数；此入口不能推断普通自建实例的支持情况。
