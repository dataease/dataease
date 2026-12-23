# GaussDB 物理字段、大小写与标识符引用

> 物理名称有空格、保留字、大写字母或模式限定符时读。

{{shared:pg/identifiers}}

带空格的例子为 `SELECT o."Order Date" FROM "Sales"."Orders" o`。

字符序决定字符串值怎样比较和排序。先区分物理列名大小写与列值的排序规则，后者还与列、表、模式、数据库、连接设置及显式 COLLATE 有关。
