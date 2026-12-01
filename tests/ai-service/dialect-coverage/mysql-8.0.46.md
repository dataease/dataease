# MySQL 8.0.46 只读方言对照

[逐项索引](mysql-8.0.46.tsv) 记录 2026-12-01 核对的 SQL 语法、类型和函数。最后两列是宿主的专题 ID 与厂商依据。运行时只注册 mysql/topics 目录中的 Markdown。比较增量时，先查版本对应的函数名、别名和签名，再检查对应正文中的输入、结果及使用前提。

| 来源 | 索引条数 | 核对方式 |
| --- | ---: | --- |
| 查询语法与类型 | 93 | 核对投影、分组、集合、连接、分页、窗口和类型。锁定读、写文件与会话赋值在 compatibility 说明使用边界。 |
| 函数与运算符手册 | 496 | 按名字、签名、官方章节锚点记录，允许别名和运算符在不同语境中出现。 |
| Server 原生注册表 | 347 | 按 8.0.46 版本的 item_create.cc 行号记录参数个数和适用的奇偶约束。内部字典与有副作用的入口转至 operational-scope。 |
| 可加载函数 | 92 | 按去重后的名字对账，组件启用和权限的前提见专题。 |
| sys 辅助函数 | 22 | 按 sys 限定名对照参数和返回值；实际可见性取决于 sys 与 Performance Schema。 |

实际验收使用 MySQL 8.0.46。四笔订单的窗口累计额在第二页为 35、42，对应订单 3、4。另有 27 条只读样例覆盖日期、递归、集合、JSON、文本与空间等功能。企业组件与模式限定项在相应专题说明前提。不同来源的行数分别统计，同一函数可能出现在多个来源。

[MySQL 8.0 查询语法](https://dev.mysql.com/doc/refman/8.0/en/select.html) · [函数与运算符](https://dev.mysql.com/doc/refman/8.0/en/built-in-function-reference.html) · [8.0.46 实现](https://github.com/mysql/mysql-server/blob/mysql-8.0.46/sql/item_create.cc) · [可加载函数](https://dev.mysql.com/doc/refman/8.0/en/loadable-function-reference.html) · [sys 函数](https://dev.mysql.com/doc/refman/8.0/en/sys-schema-functions.html)
