# dict functions · dict_mapping 至 dictionary_get

> 在 StarRocks 3.5 用已有字典查值、处理缺键或读取字典对象的返回字段时读。

### dict_mapping

`dict_mapping("[<db_name>.]<dict_table>", key_column_expr_list [, <value_column> ] [, <null_if_not_exist>] ) key_column_expr_list ::= key_column_expr [, key_column_expr ... ] key_column_expr ::= <column_name> | <expr>`

查询已有主键字典表，复合主键按定义顺序传入全部键，返回所选值列的类型。3.5 手册限定存算一体部署。

### dictionary_get

`dictionary_get('dictionary_object_name', key_expression_list, [NULL_IF_NOT_EXIST]) key_expression_list ::= key_expression [, ...] key_expression ::= column_name | const_value`

查询已有字典对象，返回由值列组成的 STRUCT，可按字段名读取。两个函数的缺键选项默认为 false，找不到键时报错；设为 true 时缺键返回 SQL NULL。该选项只处理缺键，字典本身必须存在。
