# 剪裁、拼接、替换、填充与大小写

> 提取子串、按分隔符取值、拼接文本，或计算字符串位置时读。

下列 s、needle、sep 都是字符串，pos 和 n 为整数。非二进制字符串的位置和长度按字符计算，位置从 1 起。二进制串以字节为单位。
长度为负等边界因函数而异。多数函数有 NULL 参数即返回 NULL。

- `CONCAT(s,...)` 串接任一 NULL 即 NULL。`CONCAT_WS(sep,s,...)` 跳过 NULL 字段但保留空串，sep 若为
  NULL 则返回 NULL。`CONCAT_WS('/','A',NULL,'B')` 为 'A/B'。
- `LEFT(s,n)`、`RIGHT(s,n)` 取开头或末尾 n 字符。`SUBSTRING(s,pos[,n])`、
  `SUBSTRING(s FROM pos [FOR n])` 从 pos 截取，负 pos 从末尾计。`SUBSTR` 与 `MID` 都支持两种签名。
  `MID('ABCD',-2,1)` 得 'C'。`SUBSTRING_INDEX(s,sep,count)` 取从左（正数）或从右（负数）第 count
  个分隔界限一侧，如 `SUBSTRING_INDEX('a/b/c','/',-2)` 为 'b/c'。
- `LOCATE(needle,s[,pos])`、`INSTR(s,needle)`、`POSITION(needle IN s)` 给出首次出现的字符位置，
  未找到返回 0。如 `LOCATE('a','baab',3)` 得 3。`REPLACE(s,old,new)` 替换全部匹配，区分大小写。
  `INSERT(s,pos,n,new)` 替换指定位置 n 字符，`INSERT('abcd',2,2,'X')` 得 'aXd'。
- `LOWER(s)` 或 `LCASE(s)` 转小写，`UPPER(s)` 或 `UCASE(s)` 转大写，行为取决于字符集。二进制数据先转换字符类型。如
  UPPER('Ab') 为 'AB'。`REVERSE(s)` 颠倒字符次序，`REPEAT(s,n)` 重复 n 次，`SPACE(n)` 产生 n
  个空格。
- `LPAD(s,n,pad)`、`RPAD(s,n,pad)` 左/右填充至 n 字符，过长则截断。如 `LPAD('7',3,'0')` 得 '007'。
  `LTRIM(s)`、`RTRIM(s)` 去除左/右空格。`TRIM(s)` 去两边空格。
  `TRIM([[BOTH|LEADING|TRAILING] [part] FROM] s)` 去除边界连续的指定整段。如
  `TRIM(LEADING 'ab' FROM 'ababc')` 为 'c'。

- `TRANSLATE(s,from_chars,to_chars)` 按字符位置映射替换。来源串中超出目标长度的字符从结果删除。
  `SELECT TRANSLATE('abcab','ab','X')` 得 'XcX'。
