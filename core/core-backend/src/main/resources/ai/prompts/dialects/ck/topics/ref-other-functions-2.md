# other-functions · enabledRoles 至 hasThreadFuzzer

> 在 ClickHouse 查 other-functions 的参数、写法或返回结果时读。

### enabledRoles

`enabledRoles()`

返回一个包含为当前用户启用的角色名称的数组。Array(String)

示例 `SELECT enabledRoles()`

### errorCodeToName

`errorCodeToName(error_code)`

适用于 20.12.0 起。返回 error_code 的文本形式名称。String

示例 `SELECT errorCodeToName(252)`

### finalizeAggregation

`finalizeAggregation(state)`

返回聚合操作的最终结果。Any

示例 `SELECT finalizeAggregation(arrayReduce('maxState', [1, 2, 3]))`

### flipCoordinates

`flipCoordinates(geometry)`

适用于 25.11.0 起。坐标被翻转后的几何对象。返回类型与输入类型相同。Point 或 Ring 或 Polygon 或 MultiPolygon 或 LineString 或 MultiLineString 或 Geometry

示例 `SELECT flipCoordinates((1.0, 2.0))`

### formatQuery

`formatQuery(query)`

适用于 23.10.0 起。格式化后的查询 String

示例 `SELECT formatQuery('select a, b FRom tab WHERE a > 3 and b < 3')`

### formatQueryOrNull

`formatQueryOrNull(query)`

适用于 23.11.0 起。格式化后的查询 String

示例 `SELECT formatQuery('select a, b FRom tab WHERE a > 3 and b < 3')`

### formatQuerySingleLine

`formatQuerySingleLine(query)`

适用于 23.10.0 起。格式化后的查询 String

示例 `SELECT formatQuerySingleLine('select a, b FRom tab WHERE a > 3 and b < 3')`

### formatQuerySingleLineOrNull

`formatQuerySingleLineOrNull(query)`

适用于 23.11.0 起。格式化后的 SQL 查询 String

示例 `SELECT formatQuerySingleLine('select a, b FRom tab WHERE a > 3 and b < 3')`

### formatReadableDecimalSize

`formatReadableDecimalSize(value[, precision])`

返回一个带后缀的、已四舍五入的人类可读大小字符串。String

### formatReadableQuantity

`formatReadableQuantity(value[, precision])`

适用于 20.10.0 起。以字符串形式返回带有后缀的四舍五入数字。String

### formatReadableSize

`formatReadableSize(value[, precision])`

适用于 1.1.0 起。别名 FORMAT_BYTES。返回一个四舍五入后并带有后缀的易读大小字符串。String

### formatReadableTimeDelta

`formatReadableTimeDelta(column[, maximum_unit, minimum_unit])`

适用于 20.12.0 起。以字符串形式返回时间差。String

### fuzzQuery

`fuzzQuery(query)`

适用于 26.2.0 起。模糊后的查询字符串 String

### generateRandomStructure

`generateRandomStructure([number_of_columns, seed])`

适用于 23.5.0 起。随机生成的表结构。String

示例 `SELECT generateRandomStructure()`

### generateSerialID

`generateSerialID(series_identifier[, start_value])`

适用于 25.1.0 起。返回从前一个计数器值递增产生的连续编号。UInt64

示例 `SELECT generateSerialID('id1')`

### getClientHTTPHeader

`getClientHTTPHeader(name)`

适用于 24.5.0 起。返回该 HTTP 头的值。String

示例 `SELECT getClientHTTPHeader('Content-Type')`

### getMacro

`getMacro(name)`

适用于 20.1.0 起。返回指定宏的值。String

示例 `SELECT getMacro('test')`

### getMaxTableNameLengthForDatabase

`getMaxTableNameLengthForDatabase(database_name)`

适用于 25.1.0 起。返回最大表名的长度，类型为 Integer。

示例 `SELECT getMaxTableNameLengthForDatabase('default')`

### getMergeTreeSetting

`getMergeTreeSetting(setting_name)`

适用于 25.6.0 起。返回该 MergeTree 设置的当前值。

示例 `SELECT getMergeTreeSetting('index_granularity')`

### getOSKernelVersion

`getOSKernelVersion()`

返回当前操作系统内核版本。String

示例 `SELECT getOSKernelVersion()`

### getServerSetting

`getServerSetting(setting_name')`

适用于 25.6.0 起。返回服务器设置的当前值。Any

示例 `SELECT getServerSetting('allow_use_jemalloc_memory')`

### getSetting

`getSetting(setting_name)`

适用于 20.7.0 起。返回该设置的当前值。Any

示例 `SELECT getSetting('enable_analyzer')`

### getSettingOrDefault

`getSettingOrDefault(setting_name, default_value)`

返回指定设置的当前值；如果该设置未配置，则返回 default_value。

示例 `SELECT getSettingOrDefault('custom_undef1', 'my_value')`

### getSizeOfEnumType

`getSizeOfEnumType(x)`

适用于 1.1.0 起。返回具有 Enum 类型输入值的字段数量。UInt8/16

示例 `SELECT getSizeOfEnumType(CAST('a' AS Enum8('a' = 1, 'b' = 2))) AS x`

### getSubcolumn

`getSubcolumn(nested_value, subcolumn_name)`

**示例**

示例 `SELECT getSubcolumn(array_col, 'size0'), getSubcolumn(tuple_col, 'elem_name')`

### getTypeSerializationStreams

`getTypeSerializationStreams(col)`

适用于 22.6.0 起。返回包含所有序列化子流路径的数组。Array(String)

示例 `SELECT getTypeSerializationStreams(tuple('a', 1, 'b', 2))`

### globalVariable

`globalVariable(name)`

适用于 20.5.0 起。返回变量 name 的值。Any

示例 `SELECT globalVariable('max_allowed_packet')`

### hasColumnInTable

`hasColumnInTable([hostname[, username[, password]],]database, table, column)`

适用于 1.1.0 起。如果指定的列存在，则返回 1，否则返回 0。UInt8

示例 `SELECT hasColumnInTable('system','metrics','metric')`

### hasThreadFuzzer

`hasThreadFuzzer()`

适用于 20.6.0 起。返回 Thread Fuzzer 是否已启用，类型为 UInt8

示例 `SELECT hasThreadFuzzer()`
