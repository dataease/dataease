# 对象名、类型、分区与标识

> 需要解析别名的基础表、区别行标识和主键、读取动态类型或分区号时读。

仅限当前连接已授权的物理对象。分区号、内部类型编号和行标识描述当前数据库实现，不宜作为长期业务主键。

### TABLE_NAME

`TABLE_NAME(object_name [, schema_name])`。返回别名解析后基础对象的名称。例如 `TABLE_NAME('ORDERS','APP')`。

### TABLE_SCHEMA

`TABLE_SCHEMA(object_name [, schema_name])`。返回解析后基础对象的模式名。例如 `TABLE_SCHEMA('ORDERS','APP')`。

### TYPE_NAME

`TYPE_NAME(structured_value)`。返回表达式动态类型的非限定名。例如 `TYPE_NAME(DEREF(owner_ref))`。

### TYPE_SCHEMA

`TYPE_SCHEMA(structured_value)`。返回动态类型的模式名。例如 `TYPE_SCHEMA(DEREF(owner_ref))`。

### TYPE_ID

`TYPE_ID(structured_value)`。返回动态类型的内部编号。例如 `TYPE_ID(DEREF(owner_ref))`。

### DEREF

`DEREF(ref_value)`。按有作用域的 REF 取得目标对象；未找到对象为 NULL。例如 `DEREF(owner_ref)`。

### DATAPARTITIONNUM

`DATAPARTITIONNUM(column_name)`。返回本行所在数据分区的序号。例如 `DATAPARTITIONNUM(o.order_id)`。

### DBPARTITIONNUM / NODENUMBER

`DBPARTITIONNUM(column_name)`。返回数据库分区编号。例如 `DBPARTITIONNUM(o.order_id)`。

### HASHEDVALUE / PARTITION

`HASHEDVALUE(column_name)`。返回该行分布键对应的分布映射索引。例如 `HASHEDVALUE(o.order_id)`。

### RID / RID_BIT

`RID(table_designator)`。返回当前行标识，RID_BIT 还编码表信息；不能作为稳定排序的业务键。例如 `RID_BIT(o)`。

### GENERATE_UNIQUE

`GENERATE_UNIQUE()`。返回不确定的 13 字节 CHAR FOR BIT DATA 值。例如 `HEX(GENERATE_UNIQUE())`。

### BASE_TABLE

`TABLE(SYSPROC.BASE_TABLE(schema_name, object_name)) AS b`。沿别名链返回一行，含基础模式 BASESCHEMA 和对象名 BASENAME；入参顺序与 TABLE_NAME 相反。例如 `SELECT b.baseschema,b.basename FROM TABLE(SYSPROC.BASE_TABLE('APP','ORDERS')) AS b`。

RID 在分区数据库环境可用的起点为 11.5.3。RID 返回 BIGINT，RID_BIT 返回 VARCHAR(16) FOR BIT DATA；查询不同分区部署上的旧版本前应确认修订级别。
