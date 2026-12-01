# MariaDB 表名与列名

> 物理名称包含空格、保留字、大小写或数据库限定符时读。

用反引号逐段引用数据库、表和列。别名后的点位于引用之外，例如：

```sql
SELECT o.`OrderDate` FROM `sales`.`orders` AS o
```

ANSI_QUOTES 模式会改变双引号的解释。字符串值使用单引号。
