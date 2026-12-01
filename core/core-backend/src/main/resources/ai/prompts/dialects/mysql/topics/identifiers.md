# 引用表名与列名

> 使用物理名称、大小写或限定表名时读。

需要引用表名或列名时，使用反引号，例如 `` `column_name` ``。

给库、表、列分别加引号，如 `` `sales`.`orders`.`order` ``。名称内含反引号时写两次。双引号仅在 ANSI_QUOTES
模式下用于标识符。

MySQL 8.0.46 · 2026-12-01。
[标识符](https://dev.mysql.com/doc/refman/8.0/en/identifiers.html)
