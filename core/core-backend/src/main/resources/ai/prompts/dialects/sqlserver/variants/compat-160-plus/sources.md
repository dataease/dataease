# SQL Server 兼容级别 160 起的行集和序列

> 用 GENERATE_SERIES 生成数值序列，解释图节点、图边、已配置行集或 XML 文档句柄时读。

```sql
SELECT value
FROM GENERATE_SERIES(2, 6, 2)
ORDER BY value OFFSET 0 ROWS
```

在 SQL Server 2022 起或支持此函数的 Azure SQL 上，以上查询返回 2、4、6。DE 数据集预览会在查询外再套一层 SELECT。在这里保留 OFFSET 0 ROWS，单写 ORDER BY 会使预览报错。图对象 ID 只对已有图表有意义。OPENXML 要求同一会话预先存在文档句柄，普通 XML 字段直接用 nodes()。

## EDGE_ID_FROM_PARTS

`EDGE_ID_FROM_PARTS ( object_id, graph_id )`

按图表对象 ID 与图元素 ID 构造边或节点标识文本。 返回类型 nvarchar(1000)。

## GENERATE_SERIES

`GENERATE_SERIES ( start , stop [ , step ] )`

按同类型的 start、stop 和可选非零 step 产生 value 单列表。FROM 中使用。 返回类型 table。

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
