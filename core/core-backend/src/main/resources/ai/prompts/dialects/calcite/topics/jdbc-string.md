# JDBC 转义函数：文本

> 查询 JDBC 花括号写法、核对 文本 转义名、参数或返回类型时读。

在 DataEase Calcite 1.35.40-de 直接执行以下表达式。JDBC 转义以花括号包住 fn 和调用。示例按单行常量求值，数据库身份、
当前时间以及随机值依运行环境而变。

- `{fn ASCII(string)}`。例 `{fn ASCII('abc')}` → `97`（INTEGER）。
- `{fn CHAR(integer)}`。例 `{fn CHAR(2)}` → `单个控制字符`（CHAR）。
- `{fn CONCAT(character, character)}`。例 `{fn CONCAT('a', 'a')}` → `aa`（CHAR）。
- `{fn INSERT(string1, start, length, string2)}`。例
  `{fn INSERT('abc', 2, 1, 'b')}` → `abc`（VARCHAR）。
- `{fn LCASE(string)}`。例 `{fn LCASE('abc')}` → `abc`（CHAR）。
- `{fn LENGTH(string)}`。例 `{fn LENGTH('abc')}` → `3`（INTEGER）。
- `{fn LOCATE(string1, string2 [, integer])}`。例 `{fn LOCATE('abc', 'b')}` →
  `0`（INTEGER）。
- `{fn LEFT(string, length)}`。例 `{fn LEFT('abc', 1)}` → `a`（VARCHAR）。
- `{fn LTRIM(string)}`。例 `{fn LTRIM('abc')}` → `abc`（VARCHAR）。
- `{fn REPLACE(string, search, replacement)}`。例
  `{fn REPLACE('abc', 'b', 'xy')}` → `axyc`（VARCHAR）。
- `{fn REVERSE(string)}`。例 `{fn REVERSE('abc')}` → `cba`（VARCHAR）。
- `{fn RIGHT(string, length)}`。例 `{fn RIGHT('abc', 1)}` → `c`（VARCHAR）。
- `{fn RTRIM(string)}`。例 `{fn RTRIM('abc')}` → `abc`（VARCHAR）。
- `{fn SUBSTRING(string, offset, length)}`。例 `{fn SUBSTRING('abc', 2, 1)}` →
  `b`（VARCHAR）。
- `{fn UCASE(string)}`。例 `{fn UCASE('abc')}` → `ABC`（CHAR）。

宿主 JDBC 转义表还登记以下形式。

- `{fn SOUNDEX('Smith')}` 把单词转为语音编码。实测得到 `S530`（VARCHAR）。
- `{fn REPEAT('ab',2)}` 重复字符指定次数。实测得到 `abab`（VARCHAR）。
- `{fn DIFFERENCE('Smith','Smyth')}` 比较两个文本的语音编码。实测得到 `4`（INTEGER）。
- `{fn SPACE(3)}` 生成指定数量的空格。实测得到 `'   '`（VARCHAR）。

[Apache Calcite 1.35.0 JDBC 转义参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape)
。核对日期 2026-12-01。
