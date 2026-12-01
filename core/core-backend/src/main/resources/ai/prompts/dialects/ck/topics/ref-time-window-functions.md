# time-window-functions · hop 至 windowID

> 在 ClickHouse 查 time-window-functions 的参数、写法或返回结果时读。

### hop

`hop(time_attr, hop_interval, window_interval[, timezone])`

适用于 21.12.0 起。返回对应 hopping 窗口的左闭右开区间边界值。Tuple(DateTime, DateTime)

示例 `SELECT hop(now(), INTERVAL '1' DAY, INTERVAL '2' DAY)`

### hopEnd

`hopEnd(time_attr, hop_interval, window_interval[, timezone])`

适用于 22.1.0 起。返回对应 hopping window 的开区间上界。DateTime

示例 `SELECT hopEnd(now(), INTERVAL '1' DAY, INTERVAL '2' DAY)`

### hopStart

`hopStart(time_attr, hop_interval, window_interval[, timezone])`

适用于 22.1.0 起。返回对应 hopping 窗口（跳跃窗口）包含的下边界值。DateTime

示例 `SELECT hopStart(now(), INTERVAL '1' DAY, INTERVAL '2' DAY)`

### tumble

`tumble(time_attr, interval[, timezone])`

适用于 21.12.0 起。返回对应滚动窗口的左闭右开边界。Tuple(DateTime, DateTime)

示例 `SELECT tumble(now(), toIntervalDay('1'))`

### tumbleEnd

`tumbleEnd(time_attr, interval[, timezone])`

返回对应 tumbling 窗口不包含的上边界。DateTime

示例 `SELECT tumbleEnd(now(), toIntervalDay('1'))`

### tumbleStart

`tumbleStart(time_attr, interval[, timezone])`

返回对应滚动窗口（tumbling window）的包含下界。DateTime

示例 `SELECT tumbleStart(now(), toIntervalDay('1'))`

### windowID

`windowID(time_attr, interval[, timezone])`

适用于 22.1.0 起。返回对应时间窗口的窗口标识。UInt32

示例 `SELECT windowID(now(), toIntervalDay('1'))`
