# utility functions · bar 至 version

> 在 StarRocks 3.5 查询 utility functions 的参数、写法或返回值时读。

### bar

`bar(size, min, max, width)`

绘制类似直方图的条形图，以检查数据分布。

### catalog

`catalog()`

Returns the name of the current catalog as a string.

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

查询当前会话所在的数据库。如果未选定数据库，返回空值。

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

返回面向 MySQL 协议客户端的兼容版本，查询当前 StarRocks 版本使用 CURRENT_VERSION()。

示例 `SELECT CURRENT_VERSION()`
