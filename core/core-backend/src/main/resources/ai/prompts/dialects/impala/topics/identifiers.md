# Impala 库表、列名与别名

> 物理名含保留字、Unicode 列名、大小写或多段路径，或要在分组、排序中引用别名时读。

从元数据取库、表、列的实际名称，用反引号分别包住需要引用的每一段。`` SELECT o.`date` FROM `sales`.`order` o ``。反引号中的名字仍忽略大小写。引用不能改变元数据对合法名称的限制。

`AS` 可给投影或表引用取别名。`SELECT region AS area, SUM(amount) AS total FROM orders GROUP BY region ORDER BY total DESC`。WHERE 在生成投影之前执行，在 WHERE 中按原列或表达式筛选。GROUP BY、HAVING、ORDER BY 使用顶层别名。别名嵌在其他表达式时，将原查询包装成带别名的内联视图。单行注释用 `--`，块注释用 `/* ... */`。
