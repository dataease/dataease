# 相似匹配、正则表达式与全文检索

> 做 LIKE、正则截取/替换，或用 FULLTEXT 索引搜索时读。

8.0.4+ 的 ICU 正则支持 Unicode。8.0.22+ 正则函数拒绝二进制串。选项 n 允许点匹配换行，u 表示 Unix 换行。

{{shared:mysql/pattern-search}}

`SOUNDEX(s)` 返回按英语语音编码的字符串。`a SOUNDS LIKE b` 等于比较二者 SOUNDEX，
不适合中文同音检索。

`MATCH(col1[,col2,...]) AGAINST(search_text [IN NATURAL LANGUAGE MODE
[WITH QUERY EXPANSION]|IN BOOLEAN MODE|WITH QUERY EXPANSION])`
返回浮点相关度。自然语言模式按语料计算相关度，布尔模式支持 +必需词、-排除词等检索规则，扩展模式再从初始命中扩充词汇。
`SELECT id,MATCH(title) AGAINST ('海运' IN NATURAL LANGUAGE MODE) AS score
FROM articles WHERE MATCH(title) AGAINST ('海运') ORDER BY score DESC,id`
仅取命中行。确认 FULLTEXT 索引的列组合、InnoDB/MyISAM、停用词与词长。中文等文本的效果取决于 ngram 等解析配置。
