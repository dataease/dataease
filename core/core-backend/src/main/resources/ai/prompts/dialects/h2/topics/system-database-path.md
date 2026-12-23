# 空值、数组、会话或元数据 · DATABASE_PATH 至 DISK_SPACE_USED

> 读取数据库对象类型、编号、定义或表大小时读。DATABASE_PATH、DATA_TYPE_SQL、DB_OBJECT_ID、DB_OBJECT_SQL、DECODE、DISK_SPACE_USED。

## DATABASE_PATH

`DATABASE_PATH()`

返回文件数据库的位置。内存数据库的结果为 NULL，路径属于部署信息。

示例 `DATABASE_PATH()`。本例返回 `CHARACTER VARYING`，内存库返回 NULL。

## DATA_TYPE_SQL

`DATA_TYPE_SQL (objectSchemaString, objectNameString, objectTypeString, typeIdentifierString)`

读取已知对象成员的数据类型声明，表列位置从一开始，对象不存在会返回 NULL。

示例 `DATA_TYPE_SQL('PUBLIC','sample','TABLE','1')`。本例返回 `CHARACTER VARYING`，`INTEGER`。

## DB_OBJECT_ID

`DB_OBJECT_ID({{'ROLE'|'SETTING'|'SCHEMA'|'USER'}, objectNameString | {'CONSTANT'|'CONSTRAINT'|'DOMAIN'|'INDEX'|'ROUTINE'|'SEQUENCE' |'SYNONYM'|'TABLE'|'TRIGGER'}, schemaNameString, objectNameString })`

根据对象种类、模式、名称取得 H2 内部对象编号，缺失时为 NULL。 需要数据库管理员权限。

示例 `DB_OBJECT_ID('TABLE','PUBLIC','sample')`。本例返回 `INTEGER`，对象的内部编号。

## DB_OBJECT_SQL

`DB_OBJECT_SQL({{'ROLE'|'SETTING'|'SCHEMA'|'USER'}, objectNameString | {'CONSTANT'|'CONSTRAINT'|'DOMAIN'|'INDEX'|'ROUTINE'|'SEQUENCE' |'SYNONYM'|'TABLE'|'TRIGGER'}, schemaNameString, objectNameString })`

读取对象的定义文本，仅用于已有权限的元数据诊断。 需要数据库管理员权限。

示例 `DB_OBJECT_SQL('TABLE','PUBLIC','sample')`。本例返回 `CHARACTER VARYING`，对象定义文本。

## DECODE

`DECODE(value, when1, then1 [, when2, then2 ...] [, default])`

顺序匹配值与候选，命中后返回配对结果。最后可附默认值。NULL 可与 NULL 匹配。

示例 `DECODE(2,1,'one',2,'two','other')`。本例返回 `CHARACTER VARYING`，`two`。

## DISK_SPACE_USED

`DISK_SPACE_USED(tableNameString)`

估算已知表占用空间，结果按字节计，内存库的值无需解释为磁盘容量。

示例 `DISK_SPACE_USED('sample')`。本例返回 `BIGINT`，依赖表和存储方式。
