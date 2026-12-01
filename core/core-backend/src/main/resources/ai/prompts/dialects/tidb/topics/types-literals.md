# 数据类型、字面量、字符集和显式转换

> 比较金额与文本、识别整数/时间/二进制字段、转换 JSON 或区分 SQL NULL 时读。

- 有符号或 UNSIGNED 整数 TINYINT/INT1、SMALLINT/INT2、MEDIUMINT/MIDDLEINT/INT3、INT/INTEGER/INT4、BIGINT/INT8 分别占 1、2、3、4、8 字节。BOOL/BOOLEAN 是 TINYINT(1) 同义形式，TRUE=1、FALSE=0。BIT[(m)] 表示位串。整数显示宽度不改变数值范围，8.5 默认弃用。SERIAL 是无符号自增大整数列定义的简写。
- 精确值 DECIMAL(p,s)、NUMERIC、FIXED（DEC 为同义词）以十进制定点运算，小数位 s 不大于总精度 p；金额优先显式精度。FLOAT/FLOAT4、DOUBLE [PRECISION]/FLOAT8 是近似数。REAL 默认对应 DOUBLE，REAL_AS_FLOAT 模式改其解释。浮点数不适合按相等做金额汇总。
- 文本 CHAR/CHARACTER、VARCHAR（CHARACTER VARYING、VARCHARACTER），含国家字符集形式 NCHAR、NVARCHAR；TEXT/TINYTEXT/MEDIUMTEXT/LONGTEXT 比较受字符集、排序规则影响。二进制 BINARY、VARBINARY、BLOB/TINYBLOB/MEDIUMBLOB/LONGBLOB 按字节。ENUM 取声明的一个成员，SET 取若干成员，排序时留意内部编号。字符长度用 CHAR_LENGTH，字节长度用 LENGTH。
- DATE、YEAR 为日历值。TIME[(fsp)] 可表示时长；DATETIME[(fsp)] 保存墙钟时间，TIMESTAMP[(fsp)] 随会话时区转换，fsp 为 0..6。JSON 是结构化文档；VECTOR[(D)] 为数值向量，向量专题说明维数、运算和索引条件。Self-Managed 8.5 缺少空间类型。
- 字符串用单引号；转义反斜杠受 NO_BACKSLASH_ESCAPES 影响。可用字符集前缀及 COLLATE 指定比较规则。整数、小数和科学计数如 20、1.25、1.25e2 按类型推断。十六进制 X'41'、0x41，位值 b'101'、0b101 可在数值或二进制语境中取值。DATE '2025-01-15'、TIME '08:00:00'、TIMESTAMP '2025-01-15 08:00:00' 明确字面量类别。未知值 NULL 参与算术通常传播。
- `CAST(x AS type)` 和 `CONVERT(x,type)` 支持 BINARY[(n)]、CHAR[(n)]、DATE、DATETIME[(fsp)]、DECIMAL[(p[,s])]、DOUBLE、FLOAT[(p)]、REAL、JSON、SIGNED/UNSIGNED [INTEGER]、TIME[(fsp)]、VECTOR、YEAR。字符集另用 `CONVERT(s USING charset)`、`BINARY s` 转二进制。CAST ... ARRAY 用于多值索引定义，CAST ... AT TIME ZONE 未实现。

~~~sql
SELECT CAST('12.35' AS DECIMAL(6,2))+1, CONVERT(X'4142' USING utf8mb4),
       B'101'+0, CAST('null' AS JSON) IS NULL
~~~

应得 13.35、'AB'、5、0。JSON 的 null 是一个文档值。将数字列与文本列比较可能触发隐式转换；显式统一类型可避免将不可解析字符误当数字，以及大整数经浮点转换后丢失精度。

列类型还可见 NATIONAL CHAR/CHARACTER、CHAR VARYING、NATIONAL VARCHAR[ACTER]、NCHAR VARYING 等字符别名。LONG [VARCHAR] 是兼容文本类型，ZEROFILL 属于显示属性。支持的字符集包括 ascii、latin1、binary、utf8、utf8mb4、gbk，比较的实际规则也受集群排序规则配置影响。
