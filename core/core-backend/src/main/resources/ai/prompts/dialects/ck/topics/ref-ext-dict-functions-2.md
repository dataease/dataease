# ext-dict-functions · dictGetString 至 dictIsIn

> 在 ClickHouse 查 ext-dict-functions 的参数、写法或返回结果时读。

### dictGetString

`dictGetString(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetString('all_types_dict', 'String_value', 1)`

### dictGetStringOrDefault

`dictGetStringOrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetString('all_types_dict', 'String_value', 1)`

### dictGetUInt16

`dictGetUInt16(dict_name, attr_name, id_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetUInt16('all_types_dict', 'UInt16_value', 1)`

### dictGetUInt16OrDefault

`dictGetUInt16OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetUInt16('all_types_dict', 'UInt16_value', 1)`

### dictGetUInt32

`dictGetUInt32(dict_name, attr_name, id_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值；

示例 `SELECT dictGetUInt32('all_types_dict', 'UInt32_value', 1)`

### dictGetUInt32OrDefault

`dictGetUInt32OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性的值，

示例 `SELECT dictGetUInt32('all_types_dict', 'UInt32_value', 1)`

### dictGetUInt64

`dictGetUInt64(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值；

示例 `SELECT dictGetUInt64('all_types_dict', 'UInt64_value', 1)`

### dictGetUInt64OrDefault

`dictGetUInt64OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetUInt64('all_types_dict', 'UInt64_value', 1)`

### dictGetUInt8

`dictGetUInt8(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值；否则返回在字典配置中为该属性指定的 <null_value> 元素的内容。

示例 `SELECT dictGetUInt8('all_types_dict', 'UInt8_value', 1)`

### dictGetUInt8OrDefault

`dictGetUInt8OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetUInt8('all_types_dict', 'UInt8_value', 1)`

### dictGetUUID

`dictGetUUID(dict_name, attr_name, id_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetUUID('all_types_dict', 'UUID_value', 1)`

### dictGetUUIDOrDefault

`dictGetUUIDOrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性的值，

示例 `SELECT dictGetUUID('all_types_dict', 'UUID_value', 1)`

### dictHas

`dictHas('dict_name', id_expr)`

适用于 1.1.0 起。如果键存在则返回 1，否则返回 0。UInt8

示例 `SELECT dictHas('hierarchical_dictionary', 2)`

### dictIsIn

`dictIsIn(dict_name, child_id_expr, ancestor_id_expr)`

如果 child_id_expr 不是 ancestor_id_expr 的子节点，则返回 0；如果 child_id_expr 是 ancestor_id_expr 的子节点，或与 ancestor_id_expr 相同，则返回 1。UInt8

示例 `SELECT dictIsIn('hierarchical_dictionary', 6, 3)`
