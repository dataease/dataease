# 随发行版的可选模块 · pg_freespacemap 至 xml2

> 核对扩展可用性、已安装版本，或区分可选索引、诊断与服务器模块时读。

PostgreSQL 17 可用 `SELECT name, default_version, installed_version FROM pg_catalog.pg_available_extensions ORDER BY name` 核对当前服务器可安装的扩展。返回行中的 `installed_version` 为 NULL 表示当前数据库尚未安装。当前库已安装的名称和版本见 `pg_catalog.pg_extension`。仅靠库中的扩展清单无法判断服务器预加载模块的状态。

按实际扩展版本、对象所在模式、搜索路径和执行权限选择函数。安装扩展和调整预加载配置属于管理员操作。上述目录查询用于 SQL 编辑器；计算字段按已绑定字段和公式编辑器支持的函数校验。

## pg_freespacemap

pg_freespacemap 1.2。需要统计权限。空闲空间映射中的值为估计，不实时保证可以插入的字节数。 SQL 示例见 `ext-pg-freespacemap`。

## pg_prewarm

pg_prewarm 1.2。预热及自动预热会改变缓存或启动后台任务。

## pgrowlocks

pgrowlocks 1.2。扫描指定关系读取锁持有者信息，可能耗时且结果会随并发状态变化。 SQL 示例见 `ext-pgrowlocks`。

## pg_stat_statements

pg_stat_statements 1.11。除数据库中安装扩展外还需 shared_preload_libraries 和有效查询 ID 计算配置。其他用户的查询内容受监控角色限制。 SQL 示例见 `ext-pg-stat-statements`。

## pgstattuple

pgstattuple 1.5。需要相应权限。精确版扫描关系，近似版可跳过部分页。GIN、HASH 等入口须匹配索引种类。 SQL 示例见 `ext-pgstattuple`。

## pg_surgery

pg_surgery 1.0。面向管理员的强制修改工具。

## pg_trgm

pg_trgm 1.6。按字符三元组计算。相似度范围 0 至 1。% 使用当前 similarity_threshold，<% 与 <<% 分别使用单词相似度及严格词边界阈值。对应距离为 1 减相似度。 SQL 示例见 `ext-pg-trgm`。

## pg_visibility

pg_visibility 1.2。检查表页的 all-visible/all-frozen 位和不一致记录。需要相应监控权限。 SQL 示例见 `ext-pg-visibility`。

## pg_walinspect

pg_walinspect 1.1。需要有效 LSN 区间、仍在本机的 WAL 和监控读取权限。已回收日志无法查询。 SQL 示例见 `ext-pg-walinspect`。

## postgres_fdw

postgres_fdw 1.1。需要预先配置外部服务器、映射和可读外部表。本地查询可读取已授权外部表，权限还受远端约束。 SQL 示例见 `ext-postgres-fdw`。

## seg

seg 1.4。seg 可表示端点或区间。包含和重叠操作使用区间上下界，适用于近似测量。 SQL 示例见 `ext-seg`。

## sepgsql

取决于 SELinux 的强制访问控制集成。普通分析查询没有可直接调用的标量入口。

## autoinc / insert_username / moddatetime / refint

autoinc 1.0。SPI 触发器在写操作中自动取号。 insert_username 1.0。SPI 写入触发器。 moddatetime 1.0。SPI 写入触发器。 refint 1.0。SPI 外键触发器在数据变更时执行。

## sslinfo

sslinfo 1.2。仅适合支持 SSL 的服务器构建。没有 TLS 或客户端证书时，相应字段可能为 NULL。 SQL 示例见 `ext-sslinfo`。

## tablefunc

tablefunc 1.0。crosstab 和 connectby 读取传入的来源查询或表，来源必须为已授权的固定只读查询/表。crosstab 的结果列由调用方声明，一参形式通常按行键及类别排序，双参形式显式提供类别顺序。 SQL 示例见 `ext-tablefunc`。

## tcn

tcn 1.0。表写操作发生后发送通知。

## test_decoding

供逻辑解码测试使用的输出插件。普通分析查询没有可直接调用的标量入口。

## tsm_system_rows

tsm_system_rows 1.0。在 FROM 的 TABLESAMPLE 中使用 SYSTEM_ROWS(n)，不支持 REPEATABLE。按块取样可能得到聚集样本。 SQL 示例见 `ext-tsm-system-rows`。

## tsm_system_time

tsm_system_time 1.0。在 FROM 中使用 SYSTEM_TIME(ms)，时间预算控制读取而非返回行数，不支持 REPEATABLE。 SQL 示例见 `ext-tsm-system-time`。

## unaccent

unaccent 1.1。按已安装词典规则替换带音标字符。可指定词典，也可使用扩展同模式的 unaccent 词典。 SQL 示例见 `ext-unaccent`。

## uuid-ossp

uuid-ossp 1.1。在已装库可用 v1/v1mc（时间型）、v3/v5（命名空间加名称）、v4（随机）及预置命名空间。v1 可包含主机标识。 SQL 示例见 `ext-uuid-ossp`。

## xml2

xml2 1.1。历史扩展，依赖 libxml2 等构建能力。xpath_table 可执行来源查询，只接受已授权的固定只读来源。XSLT 依实际构建和输入信任范围使用。 SQL 示例见 `ext-xml2`。
