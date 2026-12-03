# dict functions · dict_mapping 至 dictionary_get

> 在 StarRocks 3.5 查询 dict functions 的参数、写法或返回值时读。

### dict_mapping

`dict_mapping("[<db_name>.]<dict_table>", key_column_expr_list [, <value_column> ] [, <null_if_not_exist>] ) key_column_expr_list ::= key_column_expr [, key_column_expr ... ] key_column_expr ::= <column_name> | <expr>`

通过指定字典表和 key，返回该 key 所映射的 value。

### dictionary_get

`dictionary_get('dictionary_object_name', key_expression_list, [NULL_IF_NOT_EXIST]) key_expression_list ::= key_expression [, ...] key_expression ::= column_name | const_value`

查询字典对象中 key 映射的 value。
