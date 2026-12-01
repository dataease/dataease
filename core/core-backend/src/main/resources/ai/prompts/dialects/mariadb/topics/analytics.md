# MariaDB 的JSON_VALUE

> 查询 JSON_VALUE 的用途、参数或结果差异时读。

`JSON_VALUE(payload, '$.city')`

从 JSON 对象中取一个标量城市名；路径缺失返回 NULL。要把数组元素拆为行，10.6 起可用 JSON_TABLE 并为 COLUMNS 显式声明类型。
