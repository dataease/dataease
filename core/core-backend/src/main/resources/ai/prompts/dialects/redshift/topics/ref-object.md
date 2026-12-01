# Object · GET_NUMBER_ATTRIBUTES 至 UPPER_ATTRIBUTE_NAMES

> 在 Amazon Redshift 查 Object 的参数、写法或返回结果时读。

### GET_NUMBER_ATTRIBUTES

`GET_NUMBER_ATTRIBUTES( super_expression )`

示例 `SELECT GET_NUMBER_ATTRIBUTES(JSON_PARSE('{"a": 1, "b": 2, "c": 3}'))`

### LOWER_ATTRIBUTE_NAMES

`LOWER_ATTRIBUTE_NAMES( super_expression )`

返回 SUPER。

示例 `SELECT LOWER_ATTRIBUTE_NAMES(s) FROM t1`

### OBJECT

`OBJECT ( [ key1, value1 ], [ key2, value2 ...] )`

返回 SUPER。

### OBJECT_TRANSFORM

`OBJECT_TRANSFORM( input [KEEP path1 , ...] [SET path1 , value1 , ..., ... ] )`

返回 SUPER。

示例 `SELECT OBJECT_TRANSFORM( col_person KEEP '"name"."first"', '"age"', '"company"', '"country"' SET '"name"."first"', UPPER(col_person.name.first::TEXT), '"age"', col_person.age + 5, '"company"', 'Amazon' ) AS col_person_transformed FROM employees`

### UPPER_ATTRIBUTE_NAMES

`UPPER_ATTRIBUTE_NAMES( super_expression )`

返回 SUPER。
