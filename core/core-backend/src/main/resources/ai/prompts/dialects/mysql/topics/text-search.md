# 相似匹配、正则表达式与全文检索

> 做 LIKE、正则截取/替换，或用 FULLTEXT 索引搜索时读。

`s [NOT] LIKE pattern [ESCAPE 'c']` 中 % 匹配任意长度，_ 匹配一个字符。比较受排序规则影响。NOT LIKE 取反，如
`'abc' NOT LIKE 'z%'` 为 1。`'x_7' LIKE 'x!_%' ESCAPE '!'` 为 1。`STRCMP(a,b)`
按字符串规则返回 −1、0 或 1。`SOUNDEX(s)` 返回按英语语音编码的字符串。`a SOUNDS LIKE b` 等于比较二者 SOUNDEX，
不适合中文同音检索。

8.0.4+ 的 ICU 正则支持 Unicode。8.0.22+ 正则函数拒绝二进制串。可先显式转字符。m 为选项字符串，i/c 表示忽略/区分大小写，
m/n/u 分别控制多行锚点、点匹配换行、Unix 换行。pos 和 occurrence 从 1 起。正则替换的 occurrence=0 表示全部。

- `REGEXP_LIKE(s,p[,m])`、`s REGEXP p`、`s RLIKE p` 判断是否匹配。`s NOT REGEXP p`、
  `s NOT RLIKE p` 取反。如 `REGEXP_LIKE('A42','^[A-Z][0-9]+$','c')` 得 1。
- `REGEXP_INSTR(s,p[,pos[,occurrence[,return_option[,m]]]])` 给出匹配起点或结束后的字符位置，
  未匹配返回 0。`REGEXP_INSTR('A12','[0-9]+')` 为 2。
  `REGEXP_SUBSTR(s,p[,pos[,occurrence[,m]]])` 返回命中文本，无匹配为 NULL。本例返回 '12'。
- `REGEXP_REPLACE(s,p,repl[,pos[,occurrence[,m]]])` 返回替换后的字符串，如
  `REGEXP_REPLACE('A12B3','[0-9]+','#')` 为 'A#B#'。处理反斜杠时 SQL 字面量与正则各有一层解释，受
  NO_BACKSLASH_ESCAPES 影响。

`MATCH(col1[,col2,...]) AGAINST(search_text [IN NATURAL LANGUAGE MODE
[WITH QUERY EXPANSION]|IN BOOLEAN MODE|WITH QUERY EXPANSION])`
返回浮点相关度。自然语言模式按语料计算相关度，布尔模式支持 +必需词、-排除词等检索规则，扩展模式再从初始命中扩充词汇。
`SELECT id,MATCH(title) AGAINST ('海运' IN NATURAL LANGUAGE MODE) AS score
FROM articles WHERE MATCH(title) AGAINST ('海运') ORDER BY score DESC,id`
仅取命中行。确认 FULLTEXT 索引的列组合、InnoDB/MyISAM、停用词与词长。中文等文本的效果取决于 ngram 等解析配置。

MySQL 8.0.46 · 2026-12-01。
[string-comparison-functions](https://dev.mysql.com/doc/refman/8.0/en/string-comparison-functions.html)
[regexp](https://dev.mysql.com/doc/refman/8.0/en/regexp.html)
[fulltext-search](https://dev.mysql.com/doc/refman/8.0/en/fulltext-search.html)
[string-functions](https://dev.mysql.com/doc/refman/8.0/en/string-functions.html)
