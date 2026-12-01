# MongoDB Connector for BI 表名与列名

> 物理名称包含空格、保留字、大小写或模式限定符时读。

在 mongosqld 暴露的关系 schema 中按 MySQL 语法用反引号逐段引用表和列。使用连接器实际映射出的列名；嵌套字段和数组的展开粒度由 schema 决定。
