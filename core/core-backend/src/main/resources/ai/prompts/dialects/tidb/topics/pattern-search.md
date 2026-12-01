# 大小写无关 ILIKE、RE2 正则与检索

> 忽略大小写、匹配订单编码、截取首个数字串、替换模式或判断全文检索条件时读。

`s [NOT] LIKE pattern [ESCAPE c]` 用 % 匹配零到多个字符、_ 匹配一字符。普通 LIKE 按排序规则比较，TiDB 的 ILIKE 明确忽略大小写。`STRCMP(s1,s2)` 按排序规则返回 -1/0/1。例如 `SELECT 'Order-01' ILIKE 'order-%', 'a_b' LIKE 'a!_b' ESCAPE '!'` 得 1、1。

TiDB 使用 RE2；模式用字符类、重复、分组和锚点，不支持回溯引用或前后查找。REGEXP 与 RLIKE 是同义运算符，支持 NOT。match_type 字符串中 i/c 为忽略/区分大小写、m 为多行、s 允许点号匹配换行。二进制串应用 CONVERT 转为文本后匹配。

- `REGEXP_LIKE(s,pat[,match_type])` 返回 0 或 1。
- `REGEXP_INSTR(s,pat[,start[,n[,end_flag[,match_type]]]])` 返回第 n 次匹配的起始字符位置，end_flag=1 返回末尾后一位；找不到为 0。start 和 n 默认从 1 起。
- `REGEXP_SUBSTR(s,pat[,start[,n[,match_type]]])` 返回匹配文本，未命中为 NULL。
- `REGEXP_REPLACE(s,pat,repl[,start[,n[,match_type]]])` 返回替换后的文本，n 默认 0 表示所有匹配。

~~~sql
SELECT REGEXP_LIKE('P42','^p[0-9]+$','i'),
       REGEXP_INSTR('A12B3','[0-9]+'), REGEXP_SUBSTR('A12B3','[0-9]+',1,2),
       REGEXP_REPLACE('A12B3','[0-9]+','#')
~~~

预期依次为 1、2、'3'、'A#B#'。SOUNDEX、SOUNDS LIKE 在本基线不可用。自建 8.5 常规发行版的 MATCH(...) AGAINST(...) 与 FULLTEXT 索引无法用于全文排名；部分 TiDB Cloud Starter 区域的全文检索是单独部署能力。普通文本检索可先用 LIKE、ILIKE 或 REGEXP。

TiDB 的正则替换可引用编号 0 至 9 的捕获组，替换字符串使用反斜杠编号，还需考虑 SQL 字面量的反斜杠转义。云端有指定全文功能和对应索引的部署还提供 FTS_MATCH_WORD(query_text,indexed_column)，按分词匹配并返回相关性分数；此入口不能推断普通自建实例的支持情况。
