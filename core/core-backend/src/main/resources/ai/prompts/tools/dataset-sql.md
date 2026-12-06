# 数据集 SQL 工具

## read_sql_guide

读取 SQL 编辑器的通用规则和指定场景的示例。查询当前执行方言的函数与语法时，用 list_dialect_topics 定位专题。

## read_sql_guide.topic

按自然年月汇总用 monthly。
明细取列用 projection，其他聚合用 aggregate，同源关联用 join，筛选参数或系统变量用 parameters。

## unsupported

向作者说明当前执行方言尚未适配 SQL 生成。可以解释已有查询，或协助核对可访问的表和字段。

## search_registered_tables

按物理名、备注或已登记的业务说明，在当前数据源已登记的表中寻找候选。选中候选后用 get_table_fields 核对字段。

## search_registered_tables.terms

本轮问题涉及的确切表名和有区分度的业务词，用英文逗号分隔。

## search_physical_tables

查过已登记的表仍找不到业务对象时，按业务词和可能的物理名检索物理表目录。再核对候选表的字段以确认用途。此步只读表名与备注。

## search_physical_tables.terms

用英文逗号分隔业务词或物理名，最多 12 项，合计最多 512 个字符。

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

提交一条完整的只读查询作为编辑器建议，由作者决定是否应用、运行或保存。

## propose_sql.sql

要提交给作者的完整 SQL。

## propose_sql.invalid

请提交一条以 SELECT 或 WITH 开头的完整只读查询。

## propose_sql.read_query

建议需要是单条只读查询。请检查语句类型和查询边界。

## propose_sql.parse

当前执行模式无法完整解析这条查询。请简化写法并重新核对引用。

## propose_sql.native_syntax

建议使用了与当前执行方言不兼容的分页语法。请查阅当前方言的分页写法。

## propose_sql.explanation_only

作者请求解释。系统会按当前草稿结构或所问概念给出说明，本轮无需提交 SQL 建议。

## propose_sql.unsupported_shape

当前执行模式无法静态核对这种查询结构、函数或语法。可以说明受限部分，或改用能核对的写法。

## propose_sql.identifier

当前执行链无法准确表示该物理标识符。核对原始名称与执行方言的定界符。

## propose_sql.namespace

物理表的限定名必须匹配当前节点核对的命名空间。跨源模式由 DataEase 绑定节点的数据源，SQL 中使用该源内的表原名。

## propose_sql.table_unchecked

建议引用了本轮尚未核对的物理表。请在当前节点的数据源内按需核对相关表。

## propose_sql.column_unchecked

建议中有列无法映射到本轮核对的物理字段或已定义的查询别名。请核对原名、大小写和作用域。

## propose_sql.ambiguous

当前元数据或查询作用域无法唯一识别引用。请确认对象或明确引用限定。

## propose_sql.wildcard_intent

查询默认显式选择任务需要的字段。作者明确要求全部字段时才能使用投影通配符。COUNT(*) 用于计数。

## propose_sql.wildcard_scope

通配符的完整字段范围尚未核对。请核对完整表结构或改为显式投影。

## propose_sql.output_change

建议的输出列需要作者确认。保留当前草稿，等待作者明确回复「确认输出列」。确认后重新核对原建议涉及的表和字段，保持建议的输出列名、来源字段和表达式。

## propose_sql.table_outside_task

只能用作者本轮提到的词检索，或核对作者指定、当前草稿使用、或由本轮原词唯一匹配的表。未确定对象时请作者提供确切表名或更具体的业务名称。

## propose_sql.preview_unconfirmed

这次预览缺少可用于修正的事实或该工具超出本次诊断范围。请根据已确认的预览状态说明缺项。仅核对原数据源中涉及的表字段，作者可在编辑器手动运行。
