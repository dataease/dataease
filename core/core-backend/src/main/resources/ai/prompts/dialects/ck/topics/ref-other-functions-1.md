# other-functions · FQDN 至 enabledProfiles

> 在 ClickHouse 查 other-functions 的参数、写法或返回结果时读。

### FQDN

`FQDN()`

别名 fullHostName。返回 ClickHouse 服务器的完全限定域名。String

示例 `SELECT fqdn()`

### MACNumToString

`MACNumToString(num)`

适用于 1.1.0 起。返回格式为 AA:BB:CC:DD:EE:FF 的 MAC 地址字符串。String

示例 `SELECT MACNumToString(149809441867716) AS mac_address`

### MACStringToNum

`MACStringToNum(s)`

返回一个 UInt64 数值。UInt64

示例 `SELECT MACStringToNum('01:02:03:04:05:06') AS mac_numeric`

### MACStringToOUI

`MACStringToOUI(s)`

适用于 1.1.0 起。前三个字节对应的 UInt64 数值。UInt64

示例 `SELECT MACStringToOUI('00:50:56:12:34:56') AS oui`

### authenticatedUser

`authenticatedUser()`

适用于 25.11.0 起。别名 authUser。已通过身份验证用户的名称。String

示例 `SELECT currentUser(), authenticatedUser()`

### bar

`bar(x, min, max[, width])`

适用于 1.1.0 起。返回一个使用 Unicode 绘制的条形字符串。String

### blockNumber

`blockNumber()`

适用于 1.1.0 起。该行所在数据块的序列号。UInt64

示例 `SELECT blockNumber()`

### blockSerializedSize

`blockSerializedSize(x1[, x2[, ...]])`

返回在不使用压缩的情况下，包含这些值的数据块写入磁盘时占用的字节数。UInt64

示例 `SELECT blockSerializedSize(maxState(1)) AS x`

### blockSize

`blockSize()`

适用于 1.1.0 起。返回当前数据块中的行数。UInt64

示例 `SELECT blockSize()`

### buildId

`buildId()`

适用于 20.5.0 起。返回构建 ID。String

示例 `SELECT buildId()`

### byteSize

`byteSize(arg1[, arg2, ...])`

适用于 21.1.0 起。返回对参数在内存中字节大小的估算值。UInt64

示例 `SELECT byteSize('string')`

### catboostEvaluate

`catboostEvaluate(path_to_model, feature_1[, feature_2, ..., feature_n])`

适用于 22.9.0 起。返回模型评估结果。Float64

示例 `SELECT catboostEvaluate('/root/occupy.bin', Temperature, Humidity, Light, CO2, HumidityRatio) AS prediction FROM occupancy LIMIT 1`

### colorOKLABToSRGB

`colorOKLABToSRGB(tuple [, gamma])`

适用于 26.2.0 起。返回一个表示 sRGB 颜色值的元组 (R, G, B)。Tuple(Float64, Float64, Float64)

示例 `SELECT colorOKLABToSRGB((0.4466, 0.0991, 0.44)) AS rgb`

### colorOKLCHToSRGB

`colorOKLCHToSRGB(tuple [, gamma])`

适用于 25.7.0 起。返回一个表示 sRGB 颜色值的元组 (R, G, B)。Tuple(Float64, Float64, Float64)

示例 `SELECT colorOKLCHToSRGB((0.6, 0.12, 40)) AS rgb`

### colorSRGBToOKLAB

`colorSRGBToOKLAB(tuple[, gamma])`

适用于 26.2.0 起。返回一个 (L, a, b) 元组，表示 OKLAB 颜色空间的值。Tuple(Float64, Float64, Float64)

示例 `SELECT colorSRGBToOKLAB((128, 64, 32), 2.2) AS lab`

### colorSRGBToOKLCH

`colorSRGBToOKLCH(tuple[, gamma])`

返回一个元组 (L, C, H)，表示 OKLCH 颜色空间的值。Tuple(Float64, Float64, Float64)

示例 `SELECT colorSRGBToOKLCH((128, 64, 32), 2.2) AS lch`

### connectionId

`connectionId()`

适用于 21.3.0 起。返回当前客户端的连接 ID。UInt64

示例 `SELECT connectionId()`

### countDigits

`countDigits(x)`

适用于 20.8.0 起。返回表示 x 所需的位数。UInt8

### currentDatabase

`currentDatabase()`

别名 current_database, SCHEMA, DATABASE。返回当前数据库的名称。String

示例 `SELECT currentDatabase()`

### currentProfiles

`currentProfiles()`

适用于 21.9.0 起。返回一个包含当前用户所有设置配置文件名称的数组。Array(String)

示例 `SELECT currentProfiles()`

### currentQueryID

`currentQueryID()`

适用于 25.2.0 起。别名 current_query_id。**示例**

示例 `SELECT currentQueryID()`

### currentRoles

`currentRoles()`

返回一个数组，其中包含授予当前用户的角色。Array(String)

示例 `SELECT currentRoles()`

### currentSchemas

`currentSchemas(bool)`

适用于 23.7.0 起。别名 current_schemas。返回一个仅包含当前数据库名称的单元素数组。Array(String)

示例 `SELECT currentSchemas(true)`

### currentUser

`currentUser()`

适用于 20.1.0 起。别名 current_user, user。返回当前用户的名称；否则返回发起该查询的用户的登录名。String

示例 `SELECT currentUser()`

### defaultProfiles

`defaultProfiles()`

适用于 21.9.0 起。返回当前用户默认设置配置文件名称的数组。Array(String)

示例 `SELECT defaultProfiles()`

### defaultRoles

`defaultRoles()`

返回当前用户的默认角色组成的数组。Array(String)

示例 `SELECT defaultRoles()`

### defaultValueOfArgumentType

`defaultValueOfArgumentType(expression)`

对数值返回 0，对字符串返回空字符串，对 Nullable 类型返回 NULL。UInt8 或 String 或 NULL

示例 `SELECT defaultValueOfArgumentType(CAST(1 AS Int8))`

### defaultValueOfTypeName

`defaultValueOfTypeName(type)`

返回给定类型名的默认值：数值类型为 0，字符串类型为空字符串，对于 Nullable 的 UInt8 或 String 或 NULL 则返回 NULL。

示例 `SELECT defaultValueOfTypeName('Int8')`

### displayName

`displayName()`

返回配置中的 display_name 值；如果未设置，则返回服务器的 FQDN (完全限定域名) 。String

示例 `SELECT displayName()`

### dumpColumnStructure

`dumpColumnStructure(x)`

适用于 1.1.0 起。返回用于表示该值的列结构的描述。String

示例 `SELECT dumpColumnStructure(CAST('2018-01-01 01:02:03', 'DateTime'))`

### enabledProfiles

`enabledProfiles()`

适用于 21.9.0 起。返回一个数组，包含当前 USER 已启用的设置配置文件名称。Array(String)

示例 `SELECT enabledProfiles()`
