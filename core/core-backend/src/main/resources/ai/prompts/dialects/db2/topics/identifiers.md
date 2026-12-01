# IBM Db2 LUW 11.5 表名与列名

> 物理名称包含空格、保留字、大小写或模式限定符时读。

双引号限定区分大小写的名称，例如 `s."OrderDate"`。未引用的普通标识符折叠为大写。当前连接查询同库的表用 schema.table。模式、表、列分别引用，例如 `SELECT o."OrderDate" FROM "Sales"."Orders" AS o`；名称内的双引号写两次。单引号用于字符串常量。
