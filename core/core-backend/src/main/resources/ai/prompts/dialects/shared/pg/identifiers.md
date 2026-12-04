按编辑器绑定的元数据引用实际物理名，尤其留意从 Excel 或外部表导入后保留大小写的列。用点号分隔模式（schema）、表、列，用双引号逐段引用并保留大小写，如 `"sales"."Orders"`、`s."OrderDate"`。名称内的双引号写成两个。空格和保留字也可这样引用，如 `"Order Date"`、`"order"`。单引号用于字符串，如 `status = 'paid'`。

给表起别名后按别名引用，例如 `SELECT o."OrderDate" FROM "sales"."Orders" AS o`。
