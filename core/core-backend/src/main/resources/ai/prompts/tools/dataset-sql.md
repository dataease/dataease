# 数据集 SQL 工具

## read_sql_guide

读取 SQL 编辑器的通用规则和指定场景的示例。查询当前执行方言的函数与语法时，用 list_dialect_topics 定位专题。

## read_sql_guide.topic

按自然年月汇总用 monthly。
明细取列用 projection，其他聚合用 aggregate，同源关联用 join，筛选参数或系统变量用 parameters。

## unsupported

向作者说明当前执行方言尚未适配 SQL 生成。可以解释已有查询，或协助核对可访问的表和字段。

## search_registered_tables

按物理名、备注或已登记的业务说明，在当前数据源已登记的表中寻找候选。可用 get_table_fields 比较本轮返回的候选。

## search_registered_tables.terms

业务词、可能的物理名、译名或纠正后的拼写，用英文逗号分隔，最多 12 项。

## search_physical_tables

用业务对象的名称、译名或同义词检索物理表名和备注。返回本轮新增的候选。CLARIFY_SEARCH_TERM 表示检索词只有通用词，尚未查目录。从提问中提取具体的业务线索；若线索已用尽，请作者补充。

## search_physical_tables.terms

业务词、可能的物理名、译名或同义词，用英文逗号分隔，最多 12 项，合计最多 512 个字符。

## get_table_fields

读取指定表的实时字段。业务口径依据已登记的业务名称、说明或明确的取值与含义。物理备注和别名可用来挑选候选字段。

## get_table_fields.table

优先使用表目录返回的原名，保留大小写。引用已有 SQL 时可用当前 Schema 的限定表名。

## get_named_table_fields

刷新已知物理列的元数据。需要根据拼写或业务含义辨认字段时，使用 get_table_fields 查看整表结构。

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

作者要求查询业务记录、生成或改写 SQL 时，用此工具提交完整的只读查询。使用当前任务允许的物理表，按需读取字段说明，已知列名无需预读。无表查询可直接提交。服务端尽可能按编辑器运行逻辑只读预览一行，反馈校验状态和必要的纠正提示，不返回数据行。作者可在编辑器里应用、运行或保存建议。

## propose_sql.sql

要提交给作者的完整 SQL。

## propose_sql.read_query

建议需要是单条只读查询。请检查语句类型和查询边界。

## propose_sql.parse

服务端无法从查询中确认只读性或物理表范围。请简化写法并重新核对引用。

## propose_sql.native_syntax

本次查询执行失败。结合 databaseError、当前方言和已核对的字段分析原因，有依据时修正并重新提交。VALIDATION 只表示查询失败，缺少详情时不要猜测具体原因。

## propose_sql.preview_failed

本次预览失败，原因尚未确认。向作者说明已知情况，有独立依据时再修正并重新提交。不要让作者应用这条失败的建议后自行运行。

## cross.unavailable

当前执行路径未能提供跨源预览，没有生成建议卡。直接说明这一限制并结束回答。不要推测 SQL 是否正确、建议切换模式重试、要求作者确认错误或承诺回填。

## cross.execution

DataEase 按 Calcite 语法构造跨源预览并限制行数。即使候选不写引号或排序，执行时也可能加上反引号、表前缀或按首列排序。物理库收到的语句取决于执行器。换引号不能阻止重新加引号，给常量列加 ORDER BY 1 也无法取消外层排序。

若报错指向系统添加的部分，只用两句话回答。第一句说明引擎报错和已做的修正，第二句说明当前跨源预览的限制和没有可应用的建议，到此结束。不要再提交等价 SQL，不附 SQL 示例或操作建议。尤其不要让作者在编辑器运行、切换模式、自行验证或提供更多报错。

## propose_sql.parameters_required

参数无法绑定，本次未执行 SQL，也未生成建议卡。根据作者需求、sqlBasis 和本轮日期核对参数，不要猜值或删除筛选条件。

- 能确定条件或修正参数写法时，用 propose_sql 提交修正后的 SQL 重验。
- 确需仪表板或系统在运行时传值时，保留动态参数。用新的调用编号原样重提这条 SQL。收到建议卡结果后，向作者说明取值来源和未能自动预览的原因。
- 缺少必要业务信息时，只追问缺少的内容。

## sqlserver.ordering

作者要求排序、取前 N 行或分页时，同时交付 SQL 建议和排序范围说明。DataEase 将查询作为派生表执行，SQL Server 会拒绝其中单独的 ORDER BY。

1. 首次提交前调用 read_dialect_guide。保留全部匹配行并排序时读 query，取前 N 行或分页时读 pagination。
2. 收到专题正文后，按当前版本核对写法。调用 propose_sql 时设置 followUp=true，以便在建议卡后说明排序范围。
3. 建议可应用后，先用两句话向作者说明排序范围。第一句说明“建议 SQL 是内层查询，编辑器预览顺序由最外层查询决定，图表展示顺序由图表排序决定”。第二句说明本次查询保留全部匹配行，或按内层排序选取了哪些行。

## propose_sql.sqlserver_order_by

SQL Server 拒绝了派生表中的 ORDER BY。用 read_dialect_guide 读取 query 专题，按当前版本修正排序，保留作者要求的结果范围，再用 propose_sql 提交。

## propose_sql.unsupported_shape

当前执行模式无法确认这种结构的只读性或物理表范围。可以说明受限部分，或改用能核对的写法。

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

请核对物理表原名。可直接读取作者本轮点名、sqlBasis 引用、本轮检索返回的表，也可以按作者的续答读取 previousReadTables 中对应的表。仍缺少相关候选时，再在当前数据源用业务词或译名查找。
