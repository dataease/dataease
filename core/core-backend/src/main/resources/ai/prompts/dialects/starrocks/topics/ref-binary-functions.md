# binary functions · from_binary 至 to_binary

> 在 StarRocks 3.5 查询二进制编码，需要在 VARBINARY 与 Hex、Base64 或 UTF-8 文本之间转换时读。

### from_binary

`from_binary(binary[, binary_type])`

根据指定的格式，将二进制数据转化为 VARCHAR 类型的字符串。支持的二进制格式包括 Hex, Base64，和 UTF-8。如果未指定，默认为 Hex。

示例 `select from_binary(to_binary('ABAB', 'hex'), 'hex')`

### to_binary

`to_binary(str[, binary_type])`

根据指定的二进制格式 (`binary_type`)，将 VARCHAR 字符串转换为二进制类型。支持的二进制格式包括 Hex, Base64，和 UTF-8。如果未指定，默认为 Hex。

示例 `select to_binary('ABAB', 'hex')`
