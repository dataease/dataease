# TiDB 表名、反引号、字段绑定与别名

> 引用包含空格或保留字的物理字段、用表别名限定同名列，或将建议用于计算字段时读。

{{shared:mysql/names}}

{{shared:mysql/quoted-aliases}}

直连 TiDB 按 `schema`、`table`、`column` 逐段引用。可用 WITH 定义查询，例如 `` WITH t AS (SELECT 12 AS `order`) SELECT t.`order` AS `订单号` FROM t `` 返回一行，列名“订单号”、值 12。
例如按月份取值的计算字段需绑定抽屉中实际的日期列。WITH、分页、JOIN 和 OVER 都属于查询级结构。跨源模式查询方言为 Calcite。

参数占位符 `?` 用于预处理绑定，表示数据值，不能代替表名。TiDB 支持读取系统变量 @@session.variable 等，会话变量的可见性取决于当前连接。
