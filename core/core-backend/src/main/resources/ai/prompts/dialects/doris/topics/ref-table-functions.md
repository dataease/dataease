# table functions · EXPLODE 至 POSEXPLODE

> 在 Apache Doris 3.x 查询 table functions 的参数、写法或返回值时读。

### EXPLODE

`EXPLODE(<array>)`

`EXPLODE_OUTER(<array>)`

`explode` 函数接受一个数组，会将数组的每个元素映射为单独的行。通常与 LATERAL VIEW 配合使用，以将嵌套数据结构展开为标准的平面表格式。`explode` 和 `explode_outer` 区别主要在于空值处理。

### EXPLODE_BITMAP

`EXPLODE_BITMAP(<bitmap>)`

`EXPLODE_BITMAP_OUTER(<bitmap>)`

`explode_bitmap` 表函数，接受一个位图（bitmap）类型的数据，将位图中的每个 bit（位）映射为单独的行。通常用于处理位图数据，将位图中的每个元素展开成单独的记录。需配合 Lateral View 使用。

### EXPLODE_JSON_ARRAY_DOUBLE

`EXPLODE_JSON_ARRAY_DOUBLE(<json>)`

`EXPLODE_JSON_ARRAY_DOUBLE_OUTER(<json>)`

`explode_json_array_double` 表函数，接受一个 JSON 数组，其中每个元素是双精度浮点数类型，将该 JSON 数组中的每个浮点数展开为多行，每行包含一个浮点数。配合 LATERAL VIEW 使用。

### EXPLODE_JSON_ARRAY_INT

`EXPLODE_JSON_ARRAY_INT(<json>)`

`EXPLODE_JSON_ARRAY_INT_OUTER(<json>)`

`explode_json_array_int` 表函数，接受一个 JSON 数组，其中每个元素是整数类型，将该 JSON 数组中的每个整数展开为多行，每行包含一个整数。配合 LATERAL VIEW 使用。

### EXPLODE_JSON_ARRAY_JSON

`EXPLODE_JSON_ARRAY_JSON(<json>)`

`EXPLODE_JSON_ARRAY_JSON_OUTER(<json>)`

`explode_json_array_json` 表函数，接受一个 JSON 数组，其中每个元素是 JSON 对象类型，将该 JSON 数组中的每个 JSON 对象展开为多行，每行包含一个 JSON 对象。配合 LATERAL VIEW 使用。

### EXPLODE_JSON_ARRAY_STRING

`EXPLODE_JSON_ARRAY_STRING(<json>)`

`EXPLODE_JSON_ARRAY_STRING_OUTER(<json>)`

`explode_json_array_string` 表函数，接受一个 JSON 数组，其中每个元素是字符串类型，将该 JSON 数组中的每个字符串展开为多行，每行包含一个字符串。配合 LATERAL VIEW 使用。

### EXPLODE_JSON_OBJECT

`EXPLODE_JSON_OBJECT(<json>)`

`EXPLODE_JSON_OBJECT_OUTER(<json>)`

`explode_json_object` 将 JSON 对象展开为多行，每行包含一个键值对。通常用于处理 JSON 数据，将 JSON 对象展开为更易查询的格式。该函数只支持包含元素的 JSON 对象。

### EXPLODE_MAP

`EXPLODE_MAP(map<k,v>)`

`EXPLODE_MAP_OUTER(map<k,v>)`

`explode_map` 函数接受一个 map (映射类型)，将 map（映射类型）展开成多个行，每行包含一个键值对。通常与 LATERAL VIEW 配合使用，可以支持多个 Lateral view。仅支持新优化器。

### EXPLODE_NUMBERS

`EXPLODE_NUMBERS(<n>)`

`EXPLODE_NUMBERS_OUTER(<n>)`

`explode_numbers` 表函数，接受一个整数 n，将范围的所有数字展开为多行，每行一个数字。常用于生成连续数字的序列，配合 LATERAL VIEW 使用。

### EXPLODE_SPLIT

`EXPLODE_SPLIT(<str>, <delimiter>)`

`EXPLODE_SPLIT_OUTER(<str>, <delimiter>)`

`explode_split` 表函数用于将字符串按照指定分隔符拆分为多个子字符串，并将每个子字符串展开为一行。每个子字符串作为单独的行返回，通常与 LATERAL VIEW 一起使用，便于将长字符串拆解为单独的部分，进行更细粒度的查询。

### POSEXPLODE

`POSEXPLODE(<arr>)`

`POSEXPLODE_OUTER(<arr>)`

`posexplode` 表函数，将 array 列展开成多行, 并且增加一列标明位置的列，组成 struct类型返回。需配合 Lateral View 使用, 可以支持多个 Lateral view, 仅支持新优化器。
