# GaussDB 物理字段、大小写与标识符引用

> 物理名称有空格、保留字、大写字母或模式限定符时读。

依据数据源元数据引用实际物理名。双引号定界标识符，点号分隔 schema、表、列。单引号用于文本。例如 `SELECT o."Order Date" FROM "Sales"."Orders" o`。名字本身的双引号需重复转义。保留字作为列名时写成 `"order"`。普通文本条件可写 `status = 'paid'`。

字符序决定字符串值怎样比较和排序。先区分物理列名大小写与列值的排序规则，后者还与列、表、模式、数据库、连接设置及显式 COLLATE 有关。

[关键字](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0330.html) · [客户端连接的字符集和字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1669.html) · [数据库级字符集和字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1670.html) · [模式级字符集和字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1671.html) · [表级字符集和字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1672.html) · [列级字符集字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1673.html)
