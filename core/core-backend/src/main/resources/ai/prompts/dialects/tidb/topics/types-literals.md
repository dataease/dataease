# 数据类型、字面量、字符集和显式转换

> 比较金额与文本、识别整数/时间/二进制字段、转换 JSON 或区分 SQL NULL 时读。

{{shared:mysql/types-literals}}

TiDB 8.5 默认弃用整数显示宽度。SERIAL 是无符号自增大整数列定义的简写。
VECTOR[(D)] 为数值向量，向量专题说明维数、运算和索引条件。Self-Managed 8.5 缺少空间类型。
CAST 还支持 VECTOR，CAST ... AT TIME ZONE 未实现。`BINARY s` 可转二进制。

列类型还可见 NATIONAL CHARACTER、CHAR VARYING、VARCHARACTER、NATIONAL VARCHAR[ACTER]、NCHAR VARYING 等字符别名。LONG [VARCHAR] 是兼容文本类型，ZEROFILL 属于显示属性。支持的字符集包括 ascii、latin1、binary、utf8、utf8mb4、gbk，比较的实际规则也受集群排序规则配置影响。
