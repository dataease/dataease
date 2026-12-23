# 优化提示、只读存储选择与 MPP 条件

> 分析慢查询、解释已有 SQL 的查询提示（优化提示）、区分 TiKV 和 TiFlash 下推、控制查询耗时或核对提示生效条件时读。

紧随 SELECT 的 `/*+ ... */` 注释向优化器给出建议；提示可影响计划、存储选择或该语句的资源限制。表名需与当前块的别名一致，必要时写库名。`QB_NAME(qb)` 给块命名。提示默认作用于当前查询块，`@qb` 可指定目标块。要从视图外定位内部查询块，使用 `QB_NAME(qb, view_name@query_block_name)` 将名称绑定到对应视图。能否生效取决于可用计划、版本和组件。

- MERGE_JOIN(t,...)（别名 TIDB_SMJ）与 NO_MERGE_JOIN(t,...) 选择或排除归并连接；HASH_JOIN(t,...)（TIDB_HJ）与 NO_HASH_JOIN 选择或排除哈希连接。HASH_JOIN_BUILD(t,...)、HASH_JOIN_PROBE(t,...) 选择构建/探测端。
- INL_JOIN(t,...)（TIDB_INLJ）和 INL_HASH_JOIN(t,...) 请求索引嵌套循环及其哈希变体。NO_INDEX_JOIN、NO_INDEX_HASH_JOIN 排除相应算法。INL_MERGE_JOIN 自 8.3 起弃用且被忽略；NO_INDEX_MERGE_JOIN 属于对应的排除提示。LEADING(t1,t2,...) 或 STRAIGHT_JOIN() 控制连接次序。
- SEMI_JOIN_REWRITE() 请求将 EXISTS 半连接改写；NO_DECORRELATE() 保留相关子查询，USE_TOJA(true|false) 控制 IN 子查询到连接和聚合的转换。MERGE() 请求将非递归 CTE 内联进父查询。
- HASH_AGG() 与 STREAM_AGG() 选择哈希/流式聚合。MPP_1PHASE_AGG()、MPP_2PHASE_AGG() 选择 MPP 聚合阶段数。SHUFFLE_JOIN(t,...) 与 BROADCAST_JOIN(t,...) 需要 TiFlash MPP，影响各节点间的数据分发。
- USE_INDEX(t,idx,...)、FORCE_INDEX(t,idx,...)、IGNORE_INDEX(t,idx,...) 指定候选或排除的索引；ORDER_INDEX、NO_ORDER_INDEX 影响索引顺序的利用。USE_INDEX_MERGE(t,idx,...) 与 NO_INDEX_MERGE() 请求/排除索引合并。8.5.5 起 INDEX_LOOKUP_PUSHDOWN(t,idx,...) 和 NO_INDEX_LOOKUP_PUSHDOWN(t) 控制索引回表下推。
- AGG_TO_COP()、LIMIT_TO_COP() 请求聚合或限制行数下推；READ_FROM_STORAGE(TIFLASH[t], TIKV[u]) 选择相应可用副本。表达式能由 TiDB 执行并不保证它能下推到指定的 coprocessor；使用 EXPLAIN 核对实际访问方式。
- MAX_EXECUTION_TIME(ms) 限制执行时间，MEMORY_QUOTA(n MB|GB) 给单条语句指定内存额度。READ_CONSISTENT_REPLICA() 请求一致性副本读；IGNORE_PLAN_CACHE() 跳过计划缓存；NTH_PLAN(n) 选择备选物理计划。SET_VAR(name=value) 临时改变支持的语句变量，仅最外层提示生效；RESOURCE_GROUP(name) 需要资源管控和相应权限。助手仅在用户明确需要分析此类控制时解释。

例如 `SELECT /*+ MAX_EXECUTION_TIME(1000) */ COUNT(*) FROM orders` 返回订单行数。若超时可能终止查询。提示是否受支持以及最终物理计划需在目标实例核对。

查询提示属于 SQL 语句。计算字段抽屉需要可绑定字段的公式，无法在公式中指定查询块或访问计划。
