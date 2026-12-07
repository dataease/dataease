# MongoDB Connector for BI 排序与分页

> 按 mongosqld 映射行的唯一键用 LIMIT、OFFSET 取第二页，或核对数组展开后的分页粒度时读。

若一笔订单已展开多行，订单号可能重复。取订单页时先得到每笔订单一行的结果，取明细页时追加映射中能唯一定位明细的键。

{{shared:mysql/pagination}}

此连接器经 MySQL 协议查询 mongosqld，使用映射表上的 WHERE、GROUP BY、HAVING、ORDER BY。连接、相关子查询及下推取决于 BI Connector 的能力，版本未知时按已确认的映射和语法生成。2.2 清单未承诺 MySQL 8 窗口函数。
