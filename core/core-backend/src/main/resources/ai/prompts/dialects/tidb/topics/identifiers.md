# TiDB 表名、反引号、字段绑定与别名

> 引用包含空格或保留字的物理字段、用表别名限定同名列，或将建议用于计算字段时读。

直连 TiDB 按授权元数据逐段引用 `schema`、`table`、`column`。用反引号包住每一段，名称中的反引号写两次。字符串用单引号，单引号可写两次。ANSI_QUOTES 开启后双引号用于标识符。例如

~~~sql
WITH t AS (SELECT 12 AS `order`)
SELECT t.`order` AS `订单号` FROM t
~~~

返回一行，列名“订单号”、值 12。关联同名字段写表别名。SQL 的 SELECT 可用 AS 给列起名，ORDER BY、GROUP BY、HAVING 可以引用输出别名，WHERE 引用输入字段。

计算字段助手应使用当前编辑器列出的字段引用并完成绑定，例如将日期字段绑定到按月份取值的公式。SQL 的 WITH、查询分页、JOIN 和 OVER 属于查询级结构，放在 SQL 编辑器。跨源模式查询方言为 Calcite。

参数占位符 ? 属于预处理绑定；它表示数据值，不能代替表名。TiDB 支持读取系统变量 @@session.variable 等，会话变量的可见性取决于当前连接。
