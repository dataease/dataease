# StarRocks 3.5 的物理字段、表名与列名

> 引用空格、保留字、大小写敏感的名称，或按 Catalog、库、表限定物理字段时读。

{{shared:mysql/names}}

StarRocks 可以按 Catalog、库和表限定，例如 `` `default_catalog`.`sales`.`orders` ``。
`` SELECT o.`order` AS order_id FROM `sales`.`orders` AS o `` 将物理列映射为输出列 order_id。
外表的列名、类型和日期精度按所用 Catalog 的实际映射核对。
