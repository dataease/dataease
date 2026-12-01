# ext-dict-functions · dictGet 至 dictGetOrNull

> 在 ClickHouse 查 ext-dict-functions 的参数、写法或返回结果时读。

### dictGet

`dictGet('dict_name', attr_names, id_expr)`

如果找到键，则返回与 id&#95;expr 对应的字典属性的值。

示例 `SELECT dictGet('ext_dict_test', 'c1', toUInt64(1)) AS val`

### dictGetAll

`dictGetAll(dict_name, attr_name, id_expr)`

适用于 23.5.0 起。返回与 id_expr 对应的字典属性的值，

### dictGetChildren

`dictGetChildren(dict_name, key)`

返回该键的第一层子节点。Array(UInt64)

示例 `SELECT dictGetChildren('hierarchical_dictionary', 2)`

### dictGetDate

`dictGetDate(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetDate('all_types_dict', 'Date_value', 1)`

### dictGetDateOrDefault

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetDate('all_types_dict', 'Date_value', 1)`

### dictGetDateTime

`dictGetDateTime(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetDateTime('all_types_dict', 'DateTime_value', 1)`

### dictGetDateTimeOrDefault

`dictGetDateTimeOrDefault(dict_name, attr_name, id_expr, default_value_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetDateTime('all_types_dict', 'DateTime_value', 1)`

### dictGetDescendants

`dictGetDescendants(dict_name, key, level)`

返回该键的所有后代。Array(UInt64)

示例 `SELECT dictGetDescendants('hierarchical_dictionary', 0, 2)`

### dictGetFloat32

`dictGetFloat32(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetFloat32('all_types_dict', 'Float32_value', 1)`

### dictGetFloat32OrDefault

`dictGetFloat32OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetFloat32('all_types_dict', 'Float32_value', 1)`

### dictGetFloat64

`dictGetFloat64(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetFloat64('all_types_dict', 'Float64_value', 1)`

### dictGetFloat64OrDefault

`dictGetFloat64OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetFloat64('all_types_dict', 'Float64_value', 1)`

### dictGetHierarchy

`dictGetHierarchy(dict_name, key)`

返回该键对应的所有父节点。Array(UInt64)

示例 `SELECT dictGetHierarchy('hierarchical_dictionary', 5)`

### dictGetIPv4

`dictGetIPv4(dict_name, attr_name, id_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值；

示例 `SELECT dictGetIPv4('all_types_dict', 'IPv4_value', 1)`

### dictGetIPv4OrDefault

`dictGetIPv4OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetIPv4('all_types_dict', 'IPv4_value', 1)`

### dictGetIPv6

`dictGetIPv6(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetIPv6('all_types_dict', 'IPv6_value', 1)`

### dictGetIPv6OrDefault

`dictGetIPv6OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性的值，

示例 `SELECT dictGetIPv6('all_types_dict', 'IPv6_value', 1)`

### dictGetInt16

`dictGetInt16(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt16('all_types_dict', 'Int16_value', 1)`

### dictGetInt16OrDefault

`dictGetInt16OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回字典中与 id_expr 对应的属性值，

示例 `SELECT dictGetInt16('all_types_dict', 'Int16_value', 1)`

### dictGetInt32

`dictGetInt32(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt32('all_types_dict', 'Int32_value', 1)`

### dictGetInt32OrDefault

`dictGetInt32OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt32('all_types_dict', 'Int32_value', 1)`

### dictGetInt64

`dictGetInt64(dict_name, attr_name, id_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt64('all_types_dict', 'Int64_value', 1)`

### dictGetInt64OrDefault

`dictGetInt64OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt64('all_types_dict', 'Int64_value', 1)`

### dictGetInt8

`dictGetInt8(dict_name, attr_name, id_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性值，

示例 `SELECT dictGetInt8('all_types_dict', 'Int8_value', 1)`

### dictGetInt8OrDefault

`dictGetInt8OrDefault(dict_name, attr_name, id_expr, default_value_expr)`

适用于 1.1.0 起。返回与 id_expr 对应的字典属性的值，

示例 `SELECT dictGetInt8('all_types_dict', 'Int8_value', 1)`

### dictGetKeys

`dictGetKeys('dict_name', 'attr_name', value_expr)`

适用于 25.12.0 起。

示例 `SELECT dictGetKeys('task_id_to_priority_dictionary', 'priority_level', 'high') AS ids`

### dictGetOrDefault

`dictGetOrDefault('dict_name', attr_names, id_expr, default_value)`

如果找到了键，则返回与 id_expr 对应的字典属性值。

示例 `SELECT dictGetOrDefault('ext_dict_mult', 'c1', toUInt64(999), 0) AS val`

### dictGetOrNull

`dictGetOrNull('dict_name', 'attr_name', id_expr)`

适用于 21.4.0 起。如果找到键，则返回与 id_expr 对应的字典属性的值。
