# 投影、筛选、排序、分页和 Region 抽样

> 用 LIMIT、OFFSET 按唯一键取第二页，过滤明细、限定分区或从 Region 取样时读。

DataEase SQL 预览会在查询外再取样。仅在内层 ORDER BY 时，预览中各行可能重新排序；核对分页用唯一订单号，核对汇总用分组键。

{{shared:mysql/select}}

{{shared:mysql/pagination}}

{{shared:mysql/keyset}}

预处理时可绑定上页末行的日期和订单号，如 `WHERE (ordered_at,id) > (?,?) ORDER BY ordered_at,id LIMIT 20`。

FETCH FIRST/NEXT [n] ROW/ROWS ONLY 默认 1 行。SQL 的 `TABLE t [ORDER BY ...] [LIMIT ...]` 返回整行，用于可接受 TABLE 语句的客户端。DataEase 草稿用 SELECT 明确列出所需授权列。`FROM t TABLESAMPLE REGIONS()` 按 Region 边界取样，分布依赖 Region；需要统计上均匀的样本应另选方法。

`/*+ hint(...) */` 是查询优化提示；USE/FORCE/IGNORE INDEX 指定索引偏好。SELECT STRAIGHT_JOIN 指定表的连接次序；SQL_CACHE/SQL_NO_CACHE 涉及 TiKV block cache；启用资源管控时 HIGH_PRIORITY 不再决定优先级。SQL_SMALL_RESULT、SQL_BIG_RESULT、SQL_BUFFER_RESULT 是兼容修饰符，不能据其推断执行计划。SQL_CALC_FOUND_ROWS 仅在兼容开关下接受且不提供跳过 LIMIT 的准确总数，另写 COUNT(*)。锁定读 FOR UPDATE [OF ...] [NOWAIT]、FOR SHARE、LOCK IN SHARE MODE 及 INTO OUTFILE 等带锁或输出副作用，排除在助手分析查询外。

TiDB 还解析 `VALUES ROW(1,2), ROW(3,4)` 作为由常量构成的行集，各行列数须一致。两个编辑器中需复用样例数据时，可在 SQL 中用 SELECT ... UNION ALL 构造。TABLESAMPLE 针对实际表，手册给出的可执行方法为 REGIONS()，不将解析器中的 BERNOULLI、SYSTEM、REPEATABLE 等选项当作可用保证。
