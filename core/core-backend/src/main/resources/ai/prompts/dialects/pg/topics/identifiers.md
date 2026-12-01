# 引用表名、列名与大小写

> 使用物理名称、关键字、大小写、模式限定表名或搜索路径时读。

引用表名或列名时，用双引号保留物理名称的大小写，例如 `"OrderDate"`。带模式名时分别引用，例如 `"sales"."Orders"`。未加引号的名称折叠为小写。名称中若有双引号，用两个双引号表示。单引号用于字符串字面量。

未限定的关系、类型、函数和操作符通过 search_path 解析。必要时使用已核实的模式名。别名使用后按别名引用，如 `SELECT o."OrderDate" FROM "sales"."Orders" AS o`。使用编辑器绑定的真实字段名，特别是从 Excel 或外部表导入后保留了大小写的列。

PostgreSQL 17.12，2026-12-01 核对。[词法](https://www.postgresql.org/docs/17/sql-syntax-lexical.html) · [模式搜索路径](https://www.postgresql.org/docs/17/ddl-schemas.html)
