# StarRocks 3.5 的物理字段、表名与列名

> 引用空格、保留字、大小写敏感的名称，或按 Catalog、库、表限定物理字段时读。

保留连接元数据中的原名，分别引用 Catalog、库和表，例如 `` `default_catalog`.`sales`.`orders` ``。
指定表别名后，用别名限定列。`` SELECT o.`order` AS order_id FROM `sales`.`orders` AS o ``
将物理列映射为输出列 order_id。外表的列名、类型和日期精度按所用 Catalog 的实际映射核对。

计算字段从当前数据集字段列表绑定可见列。Catalog 路径和 SQL 表别名用于数据集 SQL。
