# 对象、列与索引元数据（PARSENAME 至 TYPEPROPERTY）

> 核对架构、表、列、索引 ID、类型、文件属性或目录可见性时读。

```sql
SELECT o.name, OBJECT_SCHEMA_NAME(o.object_id) AS schema_name
FROM sys.objects AS o WHERE o.object_id = OBJECT_ID(N'sys.objects')
```

元数据可见性随对象权限变化，NULL 可能表示对象不可见。表、列、索引 ID 要在同一库解释。

## PARSENAME

`PARSENAME ('object_name' , object_piece )`

分别提取限定对象名的单一部分，或为单个标识符添加分隔符。 返回类型 sysname。 示例 `PARSENAME(N'dbo.orders', 1)`。

## $PARTITION

`[ database_name. ] $PARTITION.partition_function_name(expression)`

将输入传给现有分区函数并返回其分区号。 返回类型 int。

## QUOTENAME

`QUOTENAME ( 'character_string' [ , 'quote_character' ] )`

分别提取限定对象名的单一部分，或为单个标识符添加分隔符。 返回类型 nvarchar(258)。 示例 `QUOTENAME(N'Order Date')`。

## SCHEMA_ID

`SCHEMA_ID ( [ schema_name ] )`

架构名与 ID 互查。 返回类型 int。 示例 `SCHEMA_ID()`。

## SCHEMA_NAME

`SCHEMA_NAME ( [ schema_id ] )`

架构名与 ID 互查。 返回类型 sysname。 示例 `SCHEMA_NAME()`。

## STATS_DATE

`STATS_DATE ( object_id , stats_id )`

按对象 ID 与统计信息 ID 返回最近一次更新统计信息的时间。 返回类型 datetime。

## TEXTPTR

`TEXTPTR ( column )`

适用于旧 text、ntext、image 列的指针与指针有效性判断。 返回类型 varbinary。

## TEXTVALID

`TEXTVALID ( 'table.column' ,text_ ptr )`

适用于旧 text、ntext、image 列的指针与指针有效性判断。 返回类型 int。

## TYPE_ID

`TYPE_ID ( [ schema_name ] type_name )`

按名称或 ID 查询数据类型及其属性。 返回类型 int。 示例 `TYPE_ID(N'nvarchar')`。

## TYPE_NAME

`TYPE_NAME ( type_id )`

按名称或 ID 查询数据类型及其属性。 返回类型 sysname。 示例 `TYPE_NAME(TYPE_ID(N'int'))`。

## TYPEPROPERTY

`TYPEPROPERTY (type , property)`

按名称或 ID 查询数据类型及其属性。 返回类型 int。 示例 `TYPEPROPERTY(N'int', 'Precision')`。
