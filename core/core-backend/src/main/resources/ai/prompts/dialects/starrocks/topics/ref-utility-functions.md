# utility functions · bar 至 version

> 区分 StarRocks 产品版本与 MySQL 协议兼容号、查看当前数据库、目录、角色或最近查询 ID 时读。

### bar

`bar(size, min, max, width)`

绘制类似直方图的条形图，以检查数据分布。

### catalog

`catalog()`

返回当前目录名，类型为字符串。

示例 `select catalog()`

### current_role

`CURRENT_ROLE()`

`CURRENT_ROLE`

返回当前用户已激活的角色。

示例 `SELECT CURRENT_ROLE()`

### current_version

`CURRENT_VERSION()`

`@@version_comment`

返回当前 StarRocks 的版本字符串。

示例 `SELECT CURRENT_VERSION()`

### database

`database()`

查询当前会话所在的数据库。3.5.21 上未选定数据库时返回空字符串，LENGTH(DATABASE()) 为 0。

示例 `select database()`

### equiwidth_bucket

`equiwidth_bucket(value, min, max, buckets)`

计算等宽直方图的桶。

### host_name

`host_name()`

获取计算所在节点的主机名。该函数从 2.5 版本开始支持。

示例 `select host_name()`

### is_role_in_session

`BOOLEAN is_role_in_session(VARCHAR role_name)`

用于检查指定的角色（包括嵌套角色）在当前会话下是否已经激活。

示例 `select is_role_in_session("r1")`

### isnotnull

`ISNOTNULL(v)`

判断输入值是否为非 `NULL`。如果不是 `NULL`，返回 1。如果是 `NULL`，返回 0。

### isnull

`ISNULL(v)`

判断输入值是否为 `NULL`。如果是 `NULL`，返回 1。如果不是 `NULL`，返回 0。

### last_query_id

`VARCHAR last_query_id()`

返回最近一次执行的查询的 ID。

示例 `select last_query_id()`

### uuid

`uuid()`

以 VARCHAR 形式返回一个随机的 UUID 值。长度为36个字符，包含32个十六进制字符，由4个连字符进行连接，形式为8-4-4-4-12。

示例 `select uuid()`

### uuid_numeric

`uuid_numeric()`

返回一个数值类型的随机 UUID 值。相比`uuid`函数，该函数执行性能提升近2个数量级。

### version

`VERSION()`

返回面向 MySQL 客户端的协议兼容号。判断 StarRocks 特性需核实 CURRENT_VERSION() 或 @@version_comment 的产品版本；只知道兼容号时保留版本条件。

示例 `SELECT CURRENT_VERSION()`

例如用 `SELECT VERSION(), CURRENT_VERSION(), @@version_comment` 同时查看兼容号、产品版本和版本说明。
会话诊断属于原生 SQL。计算字段需要使用抽屉接受的公式。
