# 投影、筛选、排序、分页和 Region 抽样

> 用 LIMIT、OFFSET 按唯一键取第二页，过滤明细、限定分区或从 Region 取样时读。

DataEase SQL 预览会在查询外再取样。仅在内层 ORDER BY 时，预览中各行可能重新排序；核对分页用唯一订单号，核对汇总用分组键。

`SELECT [ALL|DISTINCT|DISTINCTROW] expr [AS alias],... [FROM tables] [WHERE predicate] [GROUP BY ...] [HAVING ...] [WINDOW ...] [ORDER BY key [ASC|DESC],...] [LIMIT n OFFSET off]`。省略 FROM 或 FROM DUAL 都可计算常量。ALL 保留重复行，DISTINCT 按全部输出列去重。WHERE 保留条件为真的行。HAVING 在聚合后筛组。

LIMIT n 限行，LIMIT offset,n 先写跳过量；LIMIT n OFFSET offset 先写行数。FETCH FIRST/NEXT [n] ROW/ROWS ONLY 默认 1 行。ORDER BY 给并列项补唯一键。连续翻页也可传上页的复合键，例如`WHERE (ordered_at,id) > (?,?) ORDER BY ordered_at,id LIMIT 20`。

~~~sql
WITH t AS (SELECT 3 id UNION ALL SELECT 2 UNION ALL SELECT 4 UNION ALL SELECT 1)
SELECT id FROM t ORDER BY id LIMIT 2 OFFSET 2
~~~

每页两行，第二页得到订单 3、4。版本未知时优先使用有唯一排序键的 LIMIT 分页。SQL 的 `TABLE t [ORDER BY ...] [LIMIT ...]` 返回整行，用于可接受 TABLE 语句的客户端。DataEase 草稿用 SELECT 明确列出所需授权列。`FROM t PARTITION(p0,p1)` 只读指定分区。`FROM t TABLESAMPLE REGIONS()` 按 Region 边界取样，分布依赖 Region；需要统计上均匀的样本应另选方法。

`/*+ hint(...) */` 是查询优化提示；USE/FORCE/IGNORE INDEX 指定索引偏好。SELECT STRAIGHT_JOIN 指定表的连接次序；SQL_CACHE/SQL_NO_CACHE 涉及 TiKV block cache；启用资源管控时 HIGH_PRIORITY 不再决定优先级。SQL_SMALL_RESULT、SQL_BIG_RESULT、SQL_BUFFER_RESULT 是兼容修饰符，不能据其推断执行计划。SQL_CALC_FOUND_ROWS 仅在兼容开关下接受且不提供跳过 LIMIT 的准确总数，另写 COUNT(*)。锁定读 FOR UPDATE [OF ...] [NOWAIT]、FOR SHARE、LOCK IN SHARE MODE 及 INTO OUTFILE 等带锁或输出副作用，排除在助手分析查询外。

TiDB 还解析 `VALUES ROW(1,2), ROW(3,4)` 作为由常量构成的行集，各行列数须一致。两个编辑器中需复用样例数据时，可在 SQL 中用 SELECT ... UNION ALL 构造。TABLESAMPLE 针对实际表，手册给出的可执行方法为 REGIONS()，不将解析器中的 BERNOULLI、SYSTEM、REPEATABLE 等选项当作可用保证。
