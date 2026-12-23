读结构时以当前列定义为准。

- TINYINT/INT1、SMALLINT/INT2、MEDIUMINT/MIDDLEINT/INT3、INT/INTEGER/INT4、BIGINT/INT8 分别对应 1、2、3、4、8 字节的整数范围。
  UNSIGNED 影响取值范围。整数显示宽度不改变范围。BOOL、BOOLEAN 是 TINYINT(1) 的别名，TRUE/FALSE 为 1/0。BIT(M) 表示位串。
- DECIMAL(p,s)、DEC、NUMERIC、FIXED 使用十进制定点运算，小数位 s 不大于总精度 p。金额按相等比较或汇总时避免浮点数，优先用显式精度，例如 `CAST('12.340' AS DECIMAL(9,2))` 返回 12.34。
  FLOAT/FLOAT4、DOUBLE [PRECISION]/FLOAT8 是近似数。REAL 默认对应 DOUBLE，REAL_AS_FLOAT 模式下对应 FLOAT。
- CHAR/CHARACTER、VARCHAR/CHARACTER VARYING、NCHAR、NVARCHAR、NATIONAL CHAR/VARCHAR、TINYTEXT/TEXT/MEDIUMTEXT/LONGTEXT
  是文本类型，比较受字符集和排序规则影响。BINARY、VARBINARY、TINYBLOB/BLOB/MEDIUMBLOB/LONGBLOB 按字节处理。
  ENUM 取一个成员，SET 取多个成员，排序和数字上下文要留意枚举成员的内部编号或位掩码。字符长度用 CHAR_LENGTH，字节长度用 LENGTH。
- DATE、YEAR 为日历值。TIME(fsp) 可表示时长，DATETIME(fsp) 保存墙钟时间，TIMESTAMP(fsp) 随会话时区转换，fsp 为 0 至 6。
  显式字面量可写 `DATE '2025-02-03'`、`TIME '12:01:02'` 和 `TIMESTAMP '2025-02-03 12:01:02'`。
- 字符串用单引号，内嵌单引号写两次，反斜杠转义受 NO_BACKSLASH_ESCAPES 影响。字符集前缀和 COLLATE 可指定比较规则。
  十六进制 `X'0F'`、`0x0F` 和位串 `b'101'`、`0b101` 的数值或字节含义取决于上下文。
  整数 20、小数 1.25、科学计数法 1e2 分别进入整数、精确数、近似数运算。NULL 表示未知，参与算术通常传播，空串与 0 各自是已知值。
- `CAST(x AS type)` 和 `CONVERT(x,type)` 的目标包括 BINARY[(n)]、CHAR[(n)]、DATE、DATETIME[(fsp)]、TIME[(fsp)]、
  DECIMAL[(p[,s])]、SIGNED [INTEGER]、UNSIGNED [INTEGER]、JSON，以及相应版本支持的 FLOAT[(p)]、DOUBLE、REAL、YEAR。
  `CONVERT(s USING charset)` 进行字符转码。`CAST(... AS type ARRAY)` 用于多值索引定义。

~~~sql
SELECT CAST('12.35' AS DECIMAL(6,2))+1, CONVERT(X'4142' USING utf8mb4),
       B'101'+0, CAST('null' AS JSON) IS NULL
~~~

应得 13.35、'AB'、5、0。JSON 的 null 是一个文档值。将数字列与文本列比较可能触发隐式转换。显式统一类型可避免将不可解析字符误当数字，以及大整数经浮点转换后丢失精度。标识码用同类型比较以保留前导零。
