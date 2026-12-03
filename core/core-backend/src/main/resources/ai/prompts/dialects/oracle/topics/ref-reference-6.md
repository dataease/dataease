# 对象引用 · DEREF 至 VALUE

> 在 Oracle Database 19c 查 对象引用 的参数、写法或返回结果时读。

### DEREF

`DEREF(expr)`

示例 `SELECT DEREF(address) FROM customer_addresses`

### MAKE_REF

`MAKE_REF({ table | view } , key [, key ]...)`

示例 `SELECT MAKE_REF (oc_inventories, 3003) FROM DUAL`

### REF

`REF (correlation_variable)`

示例 `SELECT REF(e) FROM addresses e`

### REFTOHEX

`REFTOHEX (expr)`

示例 `SELECT REFTOHEX(building) FROM location_table`

### VALUE

`VALUE(correlation_variable)`

示例 `SELECT VALUE(p) FROM persons p`
