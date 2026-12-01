# 随发行版的可选模块 · pg_freespacemap 至 xml2

> 区分核心函数、已安装扩展、可选索引、诊断与服务器模块时读。

本机业务库 17.12 中仅 plpgsql 1.0 已启用。安装文件可用与“当前数据库已经启用”是不同状态。使用扩展前先读取 `SELECT extname,extversion FROM pg_catalog.pg_extension ORDER BY extname`，并确认 extension schema、search_path、角色权限和启动设置。建扩展属于管理员变更。

## pg_freespacemap

pg_freespacemap 1.2。需要统计权限。空闲空间映射中的值为估计，不实时保证可以插入的字节数。 SQL 示例见 `ext-pg-freespacemap`。 [官方模块说明](https://www.postgresql.org/docs/17/pgfreespacemap.html)

## pg_prewarm

pg_prewarm 1.2。预热及自动预热会改变缓存或启动后台任务。 [官方模块说明](https://www.postgresql.org/docs/17/pgprewarm.html)

## pgrowlocks

pgrowlocks 1.2。扫描指定关系读取锁持有者信息，可能耗时且结果会随并发状态变化。 SQL 示例见 `ext-pgrowlocks`。 [官方模块说明](https://www.postgresql.org/docs/17/pgrowlocks.html)

## pg_stat_statements

pg_stat_statements 1.11。除数据库中安装扩展外还需 shared_preload_libraries 和有效查询 ID 计算配置。其他用户的查询内容受监控角色限制。 SQL 示例见 `ext-pg-stat-statements`。 [官方模块说明](https://www.postgresql.org/docs/17/pgstatstatements.html)

## pgstattuple

pgstattuple 1.5。需要相应权限。精确版扫描关系，近似版可跳过部分页。GIN、HASH 等入口须匹配索引种类。 SQL 示例见 `ext-pgstattuple`。 [官方模块说明](https://www.postgresql.org/docs/17/pgstattuple.html)

## pg_surgery

pg_surgery 1.0。面向管理员的强制修改工具。 [官方模块说明](https://www.postgresql.org/docs/17/pgsurgery.html)

## pg_trgm

pg_trgm 1.6。按字符三元组计算。相似度范围 0 至 1。% 使用当前 similarity_threshold，<% 与 <<% 分别使用单词相似度及严格词边界阈值。对应距离为 1 减相似度。 SQL 示例见 `ext-pg-trgm`。 [官方模块说明](https://www.postgresql.org/docs/17/pgtrgm.html)

## pg_visibility

pg_visibility 1.2。检查表页的 all-visible/all-frozen 位和不一致记录。需要相应监控权限。 SQL 示例见 `ext-pg-visibility`。 [官方模块说明](https://www.postgresql.org/docs/17/pgvisibility.html)

## pg_walinspect

pg_walinspect 1.1。需要有效 LSN 区间、仍在本机的 WAL 和监控读取权限。已回收日志无法查询。 SQL 示例见 `ext-pg-walinspect`。 [官方模块说明](https://www.postgresql.org/docs/17/pgwalinspect.html)

## postgres_fdw

postgres_fdw 1.1。需要预先配置外部服务器、映射和可读外部表。本地查询可读取已授权外部表，权限还受远端约束。 SQL 示例见 `ext-postgres-fdw`。 [官方模块说明](https://www.postgresql.org/docs/17/postgres-fdw.html)

## seg

seg 1.4。seg 可表示端点或区间。包含和重叠操作使用区间上下界，适用于近似测量。 SQL 示例见 `ext-seg`。 [官方模块说明](https://www.postgresql.org/docs/17/seg.html)

## sepgsql

取决于 SELinux 的强制访问控制集成。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/sepgsql.html)

## autoinc / insert_username / moddatetime / refint

autoinc 1.0。SPI 触发器在写操作中自动取号。 insert_username 1.0。SPI 写入触发器。 moddatetime 1.0。SPI 写入触发器。 refint 1.0。SPI 外键触发器在数据变更时执行。 [官方模块说明](https://www.postgresql.org/docs/17/contrib-spi.html)

## sslinfo

sslinfo 1.2。仅适合支持 SSL 的服务器构建。没有 TLS 或客户端证书时，相应字段可能为 NULL。 SQL 示例见 `ext-sslinfo`。 [官方模块说明](https://www.postgresql.org/docs/17/sslinfo.html)

## tablefunc

tablefunc 1.0。crosstab 和 connectby 读取传入的来源查询或表，来源必须为已授权的固定只读查询/表。crosstab 的结果列由调用方声明，一参形式通常按行键及类别排序，双参形式显式提供类别顺序。 SQL 示例见 `ext-tablefunc`。 [官方模块说明](https://www.postgresql.org/docs/17/tablefunc.html)

## tcn

tcn 1.0。表写操作发生后发送通知。 [官方模块说明](https://www.postgresql.org/docs/17/tcn.html)

## test_decoding

供逻辑解码测试使用的输出插件。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/test-decoding.html)

## tsm_system_rows

tsm_system_rows 1.0。在 FROM 的 TABLESAMPLE 中使用 SYSTEM_ROWS(n)，不支持 REPEATABLE。按块取样可能得到聚集样本。 SQL 示例见 `ext-tsm-system-rows`。 [官方模块说明](https://www.postgresql.org/docs/17/tsm-system-rows.html)

## tsm_system_time

tsm_system_time 1.0。在 FROM 中使用 SYSTEM_TIME(ms)，时间预算控制读取而非返回行数，不支持 REPEATABLE。 SQL 示例见 `ext-tsm-system-time`。 [官方模块说明](https://www.postgresql.org/docs/17/tsm-system-time.html)

## unaccent

unaccent 1.1。按已安装词典规则替换带音标字符。可指定词典，也可使用扩展同模式的 unaccent 词典。 SQL 示例见 `ext-unaccent`。 [官方模块说明](https://www.postgresql.org/docs/17/unaccent.html)

## uuid-ossp

uuid-ossp 1.1。在已装库可用 v1/v1mc（时间型）、v3/v5（命名空间加名称）、v4（随机）及预置命名空间。v1 可包含主机标识。 SQL 示例见 `ext-uuid-ossp`。 [官方模块说明](https://www.postgresql.org/docs/17/uuid-ossp.html)

## xml2

xml2 1.1。历史扩展，依赖 libxml2 等构建能力。xpath_table 可执行来源查询，只接受已授权的固定只读来源。XSLT 依实际构建和输入信任范围使用。 SQL 示例见 `ext-xml2`。 [官方模块说明](https://www.postgresql.org/docs/17/xml2.html)

PostgreSQL 17.12，2026-12-01 核对。[附录 F](https://www.postgresql.org/docs/17/contrib.html)
