# 对象、列与索引元数据（ASSEMBLYPROPERTY 至 OBJECTPROPERTYEX）

> 核对架构、表、列、索引 ID、类型、文件属性或目录可见性时读。

```sql
SELECT o.name, OBJECT_SCHEMA_NAME(o.object_id) AS schema_name
FROM sys.objects AS o WHERE o.object_id = OBJECT_ID(N'sys.objects')
```

元数据可见性随对象权限变化，NULL 可能表示对象不可见。表、列、索引 ID 要在同一库解释。

## ASSEMBLYPROPERTY

`ASSEMBLYPROPERTY('assembly_name', 'property_name')`

按程序集名称与属性读取 CLR 程序集元数据。 返回类型 sql_variant。

## COL_LENGTH

`COL_LENGTH ( 'table' , 'column' )`

读取列的定义长度（字节）、指定 ID 对应的列名或列属性。 返回类型 smallint。 示例 `COL_LENGTH(N'sys.objects', N'name')`。

## COL_NAME

`COL_NAME ( table_id , column_id )`

读取列的定义长度（字节）、指定 ID 对应的列名或列属性。 返回类型 sysname。 示例 `COL_NAME(OBJECT_ID('sys.objects'), 1)`。

## COLUMNPROPERTY

`COLUMNPROPERTY ( id , column , property )`

读取列的定义长度（字节）、指定 ID 对应的列名或列属性。 返回类型 int。 示例 `COLUMNPROPERTY(OBJECT_ID('sys.objects'), 'name', 'ColumnId')`。

## DATABASEPROPERTYEX

`DATABASEPROPERTYEX ( database , property )`

读取特定数据库的一个属性或选项。 返回类型 sql_variant。 示例 `DATABASEPROPERTYEX(DB_NAME(), 'Collation')`。

## DB_ID

`DB_ID ( [ 'database_name' ] )`

数据库名与标识之间互查。省略实参时返回当前数据库的信息。 返回类型 int。 示例 `DB_ID()`。

## DB_NAME

`DB_NAME ( [ database_id ] )`

数据库名与标识之间互查。省略实参时返回当前数据库的信息。 返回类型 nvarchar(128)。 示例 `DB_NAME()`。

## FILE_ID

`FILE_ID ( file_name )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 smallint。

## FILE_IDEX

`FILE_IDEX ( file_name )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 int。

## FILE_NAME

`FILE_NAME ( file_id )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 nvarchar(128)。

## FILEGROUP_ID

`FILEGROUP_ID ( 'filegroup_name' )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 int。

## FILEGROUP_NAME

`FILEGROUP_NAME ( filegroup_id )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 nvarchar(128)。

## FILEGROUPPROPERTY

`FILEGROUPPROPERTY ( filegroup_name , property )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 int。

## FILEPROPERTY

`FILEPROPERTY ( file_name , property )`

按当前库的逻辑文件或文件组名称、ID 查询相应名称、编号或属性。 返回类型 int。

## FULLTEXTCATALOGPROPERTY

`FULLTEXTCATALOGPROPERTY ('catalog_name' ,'property')`

读取全文目录或全文服务属性，依赖已安装组件。 返回类型 int。

## FULLTEXTSERVICEPROPERTY

`FULLTEXTSERVICEPROPERTY ('property')`

读取全文目录或全文服务属性，依赖已安装组件。 返回类型 int。

## IDENT_CURRENT

`IDENT_CURRENT( 'table_or_view' )`

依次取当前会话各范围、给定表跨会话或当前会话当前范围最近产生的标识值。 返回类型 numeric。

## IDENT_INCR

`IDENT_INCR ( 'table_or_view' )`

查看表标识列定义的步长或初始种子。 返回类型 numeric。

## IDENT_SEED

`IDENT_SEED ( 'table_or_view' )`

查看表标识列定义的步长或初始种子。 返回类型 numeric。

## INDEX_COL

`INDEX_COL ( '[ database_name . [ schema_name ] .| schema_name ] table_or_view_name', index_id , key_id )`

按表和索引键位置获取索引属性、键属性或列名。 返回类型 nvarchar。

## INDEXKEY_PROPERTY

`INDEXKEY_PROPERTY ( object_ID ,index_ID ,key_ID ,property )`

按表和索引键位置获取索引属性、键属性或列名。 返回类型 int。

## INDEXPROPERTY

`INDEXPROPERTY ( object_ID , index_or_statistics_name , property )`

按表和索引键位置获取索引属性、键属性或列名。 返回类型 int。

## MIN_ACTIVE_ROWVERSION

`MIN_ACTIVE_ROWVERSION ( )`

读取本库最后生成或当前最早活动的 rowversion。它们不是日期时间。 返回类型 binary(8)。

## OBJECT_DEFINITION

`OBJECT_DEFINITION ( object_id )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 nvarchar(max)。

## OBJECT_ID

`OBJECT_ID ( ' [ database_name . [ schema_name ] . | schema_name . ] object_name' [ , 'object_type' ] )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 int。 示例 `OBJECT_ID(N'sys.objects')`。

## OBJECT_NAME

`OBJECT_NAME ( object_id [, database_id ] )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 sysname。 示例 `OBJECT_NAME(OBJECT_ID(N'sys.objects'))`。

## OBJECT_SCHEMA_NAME

`OBJECT_SCHEMA_NAME ( object_id [, database_id ] )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 sysname。 示例 `OBJECT_SCHEMA_NAME(OBJECT_ID(N'sys.objects'))`。

## OBJECTPROPERTY

`OBJECTPROPERTY ( ID , property )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 int。

## OBJECTPROPERTYEX

`OBJECTPROPERTYEX ( id , property )`

按名称或 ID 查询对象属性、SQL 定义、对象名及所属架构。只对当前主体可见的对象返回有效元数据。 返回类型 sql_variant。
