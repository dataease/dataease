# struct functions · NAMED_STRUCT 至 STRUCT_ELEMENT

> 在 Apache Doris 3.x 查询 struct functions 的参数、写法或返回值时读。

### NAMED_STRUCT

`NAMED_STRUCT( <field_name> , <filed_value> [ , <field_name> , <filed_value> ... ] )`

Construct and return a struct based on the given strings and values. Notes: Construct and return a struct based on the given strings and values.

示例 `select named_struct('f1', 1, 'f2', 'a', 'f3', "abc"),named_struct('a', null, 'b', "v")`

### STRUCT | Struct Functions

`STRUCT( <expr1> [ , <expr2> ... ] )`

根据给定的值构造并返回 struct，参数可以是多列或常量

### STRUCT_ELEMENT

`STRUCT_ELEMENT( <struct>, '<filed_location>/<filed_name>')`

返回 struct 数据列内的某一 field

示例 `select struct_element(named_struct('f1', 1, 'f2', 'a'), 'f2'),struct_element(named_struct('f1', 1, 'f2', 'a'), 1)`
