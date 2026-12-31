# 数据集 SQL 工具

## read_sql_guide

读取 DataEase 的 SQL 规则和场景示例。

## read_sql_guide.topic

按自然年月汇总用 monthly，有 date 时可直接参考其中的方言写法。明细取列用 projection，其他聚合用 aggregate，同源关联用 join，筛选参数或系统变量用 parameters。

## unsupported

向作者说明当前执行方言尚未适配 SQL 生成。可以解释已有查询，或协助核对可访问的表和字段。

## search_registered_tables

按物理名、备注或已登记的业务说明，在当前数据源已登记的表中寻找候选。可用 get_table_fields 比较本轮返回的候选。

## search_registered_tables.terms

业务词、可能的物理名、译名或纠正后的拼写，用英文逗号分隔，最多 12 项。

## search_physical_tables

按名称、译名或同义词检索物理表名和备注。CLARIFY_SEARCH_TERM 表示只有通用词，尚未查目录，请提取更具体的业务线索。

## search_physical_tables.terms

业务词、可能的物理名、译名或同义词，用英文逗号分隔，最多 12 项，合计最多 512 个字符。

## get_table_fields

读取整表结构。按业务名称或不确定的拼写找字段时，用实际列名、注释和登记说明辨认。本轮已读整表时直接复用。

## get_table_fields.table

优先使用表目录返回的原名，保留大小写。引用已有 SQL 时可用当前 Schema 的限定表名。

## literalSupport

字段结果如有 literalSupport，按 start（本轮作者原话从 1 起的字符位置）和 length 定位原片段。equal 表示样本中该列整值匹配，item 表示分隔项匹配。结合字段含义核对筛选列和比较方式。多个命中未必来自同一行，未命中也不能排除。

## get_named_table_fields

一次核对同一张表尚未读取的已知物理列。absentFields 只表示该拼写不存在。

## get_named_table_fields.table

沿用表目录或上次字段读取返回的表名，保留大小写。

## get_named_table_fields.fields

用英文逗号分隔确切物理列名，最多 32 个。

## read_relations

读取同一数据源中两张物理表有效的关联，方向从第一张表指向第二张表。

## read_relations.fromTable

起始表的确切物理名，通常是需要保留记录的一侧。

## read_relations.toTable

另一张表的确切物理名。

## propose_sql

提交单条只读 SELECT 或 WITH。已知物理列名无需逐列预读，无表查询可直接提交。服务端按编辑器运行逻辑尽可能预览一行，返回校验反馈，不返回数据行。

## propose_sql.sql

要提交给作者的完整 SQL。

## propose_sql.read_query

建议需要是单条只读查询。请检查语句类型和查询边界。

## propose_sql.parse

未能解析查询以确认只读性和表范围。按执行方言核对定界符、括号、别名和参数边界，把复杂表达式分到命名的 CTE 中。保留原筛选范围和度量。

## propose_sql.native_syntax

本次查询执行失败。结合 databaseError、当前方言和已核对的字段诊断。VALIDATION 本身不说明具体原因。

## propose_sql.preview_failed

本次预览失败。reason 为 CONNECTION 表示连接失败，TIMEOUT 表示预览超时，READ_ONLY_SETUP 表示连接未能恢复到可查询状态，FAILED 表示原因未明。仅凭这些信息无法判断 SQL 正误，有查询相关的证据时再改写。

## preview.unavailable

当前执行路径未能提供有效的单行预览，未生成建议卡。

## cross.execution

跨源预览按 Calcite 语法重建 SQL，可能添加反引号、表前缀、分页和首列排序，实际下推语句取决于执行器。

区分候选本身与执行时的改写。候选有误时按诊断修正重验。如果引擎拒绝系统添加的部分，改写候选中的引号未必能改变下推语句。没有可行修正时说明报错、已尝试的修正和当前跨源限制。

## propose_sql.parameters_invalid

核对参数写法后重新提交。每个 $DE_PARAM{...} 条件至少包含一个 $[参数名] 或 $f2cde[系统变量]。使用非空参数名和 systemVariableNames 中的系统变量显示名。采用可选条件时，把所有系统变量都写在对应的条件块内。旧式 ${参数名} 与 $DE_PARAM{...} 分开使用。

## sqlserver.ordering

作者要求排序、取前 N 行或分页时，注意 SQL Server 会拒绝 DataEase 派生表中单独的 ORDER BY。

- 提交前按当前版本核对方言专题，缺少时用 read_dialect_guide 读取。保留全部匹配行并排序看 query，取前 N 行或分页看 pagination。
- 调用 propose_sql 时设 followUp=true。卡片生成后说明内层排序保留全部匹配行还是选取其中哪些行，以及编辑器预览顺序由最外层查询决定，图表展示顺序由图表排序决定。

## propose_sql.sqlserver_order_by

SQL Server 拒绝了派生表中的 ORDER BY。复用本轮 query 专题，尚未取得时用 read_dialect_guide 读取。按当前版本修正排序，保留作者要求的结果范围，用 propose_sql 重新提交。

## propose_sql.unsupported_shape

当前执行模式无法确认这种结构的只读性或物理表范围。将 FROM 和 JOIN 的来源改为已核对的物理表、CTE 或子查询，合并重复表达式并简化嵌套。保留总体和全部指标，无法等价改写时说明限制。

## propose_sql.table_function

FROM 或 JOIN 中出现了表函数。此处只接受可核对的物理表、CTE 或子查询。请将函数移出所有来源位置，包括子查询内部。仅更换别名或加一层 SELECT 仍会被拒绝。

## propose_sql.pg_split

PostgreSQL 展开多值文本时可用 WITH parts AS (SELECT 主体键, unnest(string_to_array(文本列, ',')) AS item FROM 已核对的表) SELECT ... FROM parts。按实际分隔符替换逗号，外层按需求处理空项、去重和聚合，保留原主体范围。

## propose_sql.identifier

当前执行链无法准确表示该物理标识符。核对原始名称与执行方言的定界符。

## propose_sql.namespace

表的限定名与当前节点不符，或省略后无法确认目标库或 schema。若 reason 为 CONNECTION（数据源连接失败）或 TIMEOUT（核对超时），请说明核对未完成，不要推断表名有误或越权。重新提交时，在 FROM 或 JOIN 中使用 expectedTableReference 给出的完整表引用，保留其中的定界符。

## propose_sql.table_unchecked

请在当前数据源内确认目标表及其权限，必要时搜索候选表或刷新元数据。

## propose_sql.column_unchecked

查询引擎未找到引用的列。请按需读取字段，检查原名、大小写、别名和作用域。

## propose_sql.ambiguous

当前元数据或查询作用域无法唯一识别引用。请确认对象或明确引用限定。

## propose_sql.table_outside_task

请核对物理表原名。可直接读取作者本轮点名、sqlBasis 引用、registeredTables 列出或本轮检索返回的表，也可以按作者的续答读取 previousReadTables 中对应的表。仍缺少相关候选时，再在当前数据源用业务词或译名查找。
