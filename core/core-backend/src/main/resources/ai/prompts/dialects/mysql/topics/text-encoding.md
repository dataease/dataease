# 字符编码、进制、列表查找与格式化

> 处理 ASCII、十六进制、Base64、位集合、排序权重或数字显示格式时读。

- `ASCII(s)` 取首字节数值，空串为 0。`ORD(s)` 对多字节首字符按字节编码折合为整数。
  `CHAR(n,... [USING charset])` 按字节值构造二进制或指定字符集的字符串。
  `SELECT ASCII('A'),ORD('A'),CHAR(65 USING utf8mb4)` 得 65、65、'A'。
- `BIN(n)`、`OCT(n)` 为整数的二/八进制文本，`HEX(n)` 为整数的十六进制文本，`HEX(s)` 把每个字节编码为两位。
  `UNHEX(hex_text)` 返还二进制，非法数字返回 NULL。`HEX('12')` 为 '3132'，`HEX(12)` 为 'C'。
  `TO_BASE64(bytes)` 编码为文本，较长结果含换行。`FROM_BASE64(s)` 解码成字节，无效输入可为 NULL。
  `TO_BASE64('AB')` 得 'QUI='。
- `ELT(n,s1,s2,...)` 返回第 n 项，越界 NULL。`FIELD(v,v1,v2,...)` 给出首个匹配的序号，未命中为 0。
  `FIND_IN_SET(s,csv_list)` 在逗号分隔值中找序号。`FIELD('B','A','B')` 与
  `FIND_IN_SET('B','A,B')` 都得 2。`MAKE_SET(bits,s1,s2,...)` 取掩码位为 1 的字符串拼成逗号列表，例
  `MAKE_SET(5,'A','B','C')` 为 'A,C'。`EXPORT_SET(bits,on,off[,sep[,n_bits]])`
  按低位到高位序列化，默认逗号与 64 位。`EXPORT_SET(5,'Y','N','/',3)` 为 'Y/N/Y'。
- `FORMAT(x,d[,locale])` 按小数位与地区千分位返回展示字符串，`FORMAT(1234.5,1,'en_US')` 为 '1,234.5'。
  排序/计算保留原数值。`QUOTE(s)` 产生含引号和必要反斜杠的 SQL 表示字符串，NULL 入参得到文本 'NULL'。
  `WEIGHT_STRING(s [AS CHAR(n)|BINARY(n)] [flags])` 产生排序比较用二进制权重。例如
  `HEX(WEIGHT_STRING(_utf8mb4'A' COLLATE utf8mb4_bin))` 可观察该规则的字节表示。内部调试用途，自
  8.0.23 弃用，结果随版本和排序规则而变。

MySQL 8.0.46 · 2026-12-01。
[string-functions](https://dev.mysql.com/doc/refman/8.0/en/string-functions.html)
