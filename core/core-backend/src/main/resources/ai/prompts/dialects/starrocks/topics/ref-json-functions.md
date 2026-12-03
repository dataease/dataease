# json functions · JSON operators 至 Overview of JSON functions and operators

> 在 StarRocks 3.5 查询 json functions 的参数、写法或返回值时读。

### JSON operators

`json_expr -> 'key'`

按键提取 JSON 子值，结果仍是 JSON，可用 CAST 转成需要的 SQL 类型。

示例 `SELECT PARSE_JSON('{"qty":3}') -> 'qty'`

### Overview of JSON functions and operators

`PARSE_JSON(text)`

`json_expr -> 'key'`

从字符串解析 JSON 后可以按键读取字段。要返回 SQL 数值或字符串，可选类型化提取或显式 CAST。
