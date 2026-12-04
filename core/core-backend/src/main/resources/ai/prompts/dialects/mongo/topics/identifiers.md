# MongoDB BI 的物理字段和映射表名

> 查 mongosqld 映射的物理字段、带点或空格的列名、保留字和表别名时读。

以 mongosqld 暴露的关系 schema 为准。

{{shared:mysql/names}}

若某列的完整名称是 address.city，写作 `` o.`address.city` ``，其中的点属于列名。

数组可能映射为单独的明细表。分页和联表前先确认每行代表一个文档还是一个数组元素，按映射键关联。嵌套字段的路径和数组下标也以连接器的映射为准。
