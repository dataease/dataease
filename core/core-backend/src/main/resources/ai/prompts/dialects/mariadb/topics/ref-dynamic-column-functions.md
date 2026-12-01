# Dynamic Column Functions · COLUMN_ADD 至 COLUMN_LIST

> 在 MariaDB 13.0.2 查 Dynamic Column Functions 的参数、写法或返回结果时读。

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
