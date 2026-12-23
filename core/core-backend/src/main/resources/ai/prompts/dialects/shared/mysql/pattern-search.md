`s [NOT] LIKE pattern [ESCAPE 'c']` 中 % 匹配任意长度，_ 匹配一个字符。比较受排序规则影响。NOT LIKE 取反，如
`'abc' NOT LIKE 'z%'` 为 1。`'x_7' LIKE 'x!_%' ESCAPE '!'` 为 1。`STRCMP(a,b)`
按排序规则返回 −1、0 或 1。

先用 CONVERT 等将二进制串显式转成文本再做正则匹配。选项字符串 m（match_type）中 i/c 表示忽略或区分大小写，m 控制多行锚点。
pos 和 occurrence 从 1 起，替换的 occurrence 默认 0，表示全部替换。REGEXP_INSTR 的 return_option=1 时返回结束后一位。

- `REGEXP_LIKE(s,p[,m])`、`s REGEXP p`、`s RLIKE p` 判断是否匹配。REGEXP 与 RLIKE 是同义运算符。`s NOT REGEXP p`、
  `s NOT RLIKE p` 取反。如 `REGEXP_LIKE('A42','^[A-Z][0-9]+$','c')` 得 1。
- `REGEXP_INSTR(s,p[,pos[,occurrence[,return_option[,m]]]])` 给出匹配起点或结束后的字符位置，
  未匹配返回 0。`REGEXP_INSTR('A12','[0-9]+')` 为 2。
  `REGEXP_SUBSTR(s,p[,pos[,occurrence[,m]]])` 返回命中文本，无匹配为 NULL。本例返回 '12'。
- `REGEXP_REPLACE(s,p,repl[,pos[,occurrence[,m]]])` 返回替换后的字符串，如
  `REGEXP_REPLACE('A12B3','[0-9]+','#')` 为 'A#B#'。处理反斜杠时 SQL 字面量与正则各有一层解释，受
  NO_BACKSLASH_ESCAPES 影响。

~~~sql
SELECT REGEXP_LIKE('P42','^p[0-9]+$','i'),
       REGEXP_INSTR('A12B3','[0-9]+'), REGEXP_SUBSTR('A12B3','[0-9]+',1,2),
       REGEXP_REPLACE('A12B3','[0-9]+','#')
~~~

预期依次为 1、2、'3'、'A#B#'。
