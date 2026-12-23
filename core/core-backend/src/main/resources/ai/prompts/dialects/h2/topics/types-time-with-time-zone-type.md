# 类型转换与列类型 · TIME WITH TIME ZONE Type 至 ENUM Type

> 需要类型转换与列类型的签名、输入条件或返回值时读。TIME WITH TIME ZONE Type、TIMESTAMP Type、TIMESTAMP WITH TIME ZONE Type、INTERVAL Type、JAVA_OBJECT Type、ENUM Type。

## TIME WITH TIME ZONE Type

`TIME [ ( precisionInt ) ] WITH TIME ZONE`

带 UTC 偏移的钟表时间。

示例 `CAST('23:00:00+08' AS TIME WITH TIME ZONE)`。本例返回 `TIME WITH TIME ZONE`，`23:00:00+08`。

## TIMESTAMP Type

`TIMESTAMP [ ( precisionInt ) ] [ WITHOUT TIME ZONE ]`

无偏移的本地日期时间。兼容名 DATETIME DATETIME2 SMALLDATETIME。

示例 `CAST('2024-02-29 08:00:00' AS TIMESTAMP)`。本例返回 `TIMESTAMP`，`2024-02-29 08:00:00`。

## TIMESTAMP WITH TIME ZONE Type

`TIMESTAMP [ ( precisionInt ) ] WITH TIME ZONE`

含 UTC 偏移的日期时间，按瞬时比较。

示例 `CAST('2024-02-29 08:00:00+08' AS TIMESTAMP WITH TIME ZONE)`。本例返回 `TIMESTAMP WITH TIME ZONE`，`2024-02-29 08:00:00+08`。

## INTERVAL Type

`intervalYearType | intervalMonthType | intervalDayType | intervalHourType| intervalMinuteType | intervalSecondType | intervalYearToMonthType | intervalDayToHourType | intervalDayToMinuteType | intervalDayToSecondType | intervalHourToMinuteType | intervalHourToSecondType | intervalMinuteToSecondType`

把日时分秒时长换算到兼容单位，年月区间单独处理。

示例 `CAST(INTERVAL '2' DAY AS INTERVAL HOUR)`。本例返回 `INTERVAL HOUR`，`INTERVAL '48' HOUR`。

## JAVA_OBJECT Type

`{ JAVA_OBJECT | OBJECT | OTHER } [ ( lengthInt ) ]`

序列化 Java 对象列，仅通过已知列类型处理。

示例 `CAST(NULL AS JAVA_OBJECT)`。本例返回 `JAVA_OBJECT`，`NULL`。

## ENUM Type

`ENUM (string [, ... ])`

从有序的标签集合中取一个值。

示例 `CAST('paid' AS ENUM('open','paid'))`。本例返回 `ENUM('open', 'paid')`，`paid`。
