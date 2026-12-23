# VARBYTE · FROM_HEX 至 TO_VARBYTE

> 在 Amazon Redshift 查 VARBYTE 的参数、写法或返回结果时读。

### FROM_HEX

`FROM_HEX( hex_string )`

返回 VARBYTE。

示例 `SELECT FROM_HEX('6162')`

### FROM_VARBYTE

`FROM_VARBYTE( binary_value , format )`

返回 VARCHAR。

示例 `SELECT FROM_VARBYTE('ab', 'hex')`

### GETBIT

`GETBIT( binary_value , index )`

返回 INTEGER。

示例 `SELECT GETBIT(FROM_HEX('4d'), 2)`

### TO_HEX

`TO_HEX( value )`

返回 VARCHAR。

示例 `SELECT TO_HEX(2147676847)`

### TO_VARBYTE

`TO_VARBYTE( string , format )`

返回 VARBYTE。

示例 `SELECT TO_VARBYTE('6162', 'hex')`
