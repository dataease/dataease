# 行集、图标识和序列

> 生成数值序列，解释图节点、图边、已配置行集或 XML 文档句柄时读。

当前库兼容级别未确认或低于 160 时，固定短序列可用 UNION ALL：

```sql
SELECT TOP 3 s.value
FROM (SELECT 2 AS value UNION ALL SELECT 4 UNION ALL SELECT 6) AS s
ORDER BY s.value
```

返回 2、4、6。图对象 ID 只对支持图功能并已有相应图表的数据库有意义。OPENXML 要求同一会话预先存在文档句柄，普通 XML 字段直接用 nodes()。

## EDGE_ID_FROM_PARTS

`EDGE_ID_FROM_PARTS ( object_id, graph_id )`

按图表对象 ID 与图元素 ID 构造边或节点标识文本。 返回类型 nvarchar(1000)。

## GENERATE_SERIES

`GENERATE_SERIES ( start , stop [ , step ] )`

SQL Server 2022 起且当前库兼容级别至少 160 时，按同类型的 start、stop 和可选非零 step 产生 value 单列表，在 FROM 中使用。

## GRAPH_ID_FROM_EDGE_ID

`GRAPH_ID_FROM_EDGE_ID ( edge_id )`

从图节点/边标识中提取图元素 ID 或所属表的对象 ID。 返回类型 bigint。

## GRAPH_ID_FROM_NODE_ID

`GRAPH_ID_FROM_NODE_ID ( node_id )`

从图节点/边标识中提取图元素 ID 或所属表的对象 ID。 返回类型 bigint。

## NODE_ID_FROM_PARTS

`NODE_ID_FROM_PARTS ( object_id, graph_id )`

按图表对象 ID 与图元素 ID 构造边或节点标识文本。 返回类型 nvarchar(1000)。

## OBJECT_ID_FROM_EDGE_ID

`OBJECT_ID_FROM_EDGE_ID ( edge_id )`

返回该边所属图表的对象 ID，结果为 int。

## OBJECT_ID_FROM_NODE_ID

`OBJECT_ID_FROM_NODE_ID ( node_id )`

返回该节点所属图表的对象 ID，结果为 int。

## OPENXML

`OPENXML ( idoc int [ in ] , rowpattern nvarchar [ in ] , [ flags byte [ in ] ] ) [ WITH ( SchemaDeclaration | TableName ) ]`

依靠已准备的 XML 文档句柄及行模式生成行集，可显式指定输出列。
