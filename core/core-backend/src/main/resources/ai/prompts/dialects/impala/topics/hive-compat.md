# Impala 与 Hive 的只读语法差异

> 从 HiveQL 迁移查询、判断 Hive 函数是否可用、展开数组或检查 ESRI 组件时读。

共享 Hive Metastore 能让两个引擎看到表定义。函数解析、类型转换和查询执行由实际连接的引擎完成。Impala 展开数组用集合连接或 UNNEST，Hive 的 LATERAL VIEW EXPLODE、脚本 TRANSFORM、CLUSTER BY、DISTRIBUTE BY、SORT BY 不能直接套用。全局输出排序用 ORDER BY。文件抽样用 TABLESAMPLE SYSTEM(p)，含 BUCKET 的 Hive 语法需改写。

日期与时间须核对函数返回类型和参数顺序，例如 `TO_DATE(CAST('2025-01-01' AS TIMESTAMP))` 在此引擎返回 STRING。保留 DATE 类型可用 CAST。近似去重读 NDV。4.5.0 实际注册了 CORR、COVAR_POP 和 COVAR_SAMP，旧版差异列表中的限制不适用于这些函数。Hive ESRI 地理函数需目标发行包包含实现并启用 HIVE_ESRI。用户自定义 Hive 函数是否可用取决于本集群的显式注册、版本和权限。
