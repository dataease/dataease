# Dynamic Column Functions · COLUMN_ADD 至 COLUMN_LIST

> 从 MariaDB 动态列 BLOB 按键读取值、指定返回类型或判断键存在时读。

动态列使用二进制编码。`COLUMN_GET` 要求显式指定 SQL 返回类型，缺键返回 SQL NULL。
`COLUMN_CREATE` 的值为 SQL NULL 时不保存该键。
例如 `COLUMN_GET(COLUMN_CREATE('qty',2),'qty' AS UNSIGNED)` 返回 2，
`COLUMN_EXISTS(COLUMN_CREATE('qty',2,'n',NULL),'n')` 返回 0。

### COLUMN_ADD

`COLUMN_ADD(dyncol_blob, column_nr, value [as type], [column_nr, value [as type]]...); COLUMN_ADD(dyncol_blob, column_name, value [as type], [column_name, value [as type]]...);`

### COLUMN_CHECK

`COLUMN_CHECK(dyncol_blob);`

### COLUMN_CREATE

`COLUMN_CREATE(column_nr, value [as type], [column_nr, value [as type]]...); COLUMN_CREATE(column_name, value [as type], [column_name, value [as type]]...);`

### COLUMN_DELETE

`COLUMN_DELETE(dyncol_blob, column_nr, column_nr...); COLUMN_DELETE(dyncol_blob, column_name, column_name...);`

### COLUMN_EXISTS

`COLUMN_EXISTS(dyncol_blob, column_nr); COLUMN_EXISTS(dyncol_blob, column_name);`

### COLUMN_GET

`COLUMN_GET(dyncol_blob, column_nr as type); COLUMN_GET(dyncol_blob, column_name as type);`

### COLUMN_JSON

`COLUMN_JSON(dyncol_blob)`

示例 `select item_name, COLUMN_JSON(dynamic_cols) from assets`

### COLUMN_LIST

`COLUMN_LIST(dyncol_blob);`
