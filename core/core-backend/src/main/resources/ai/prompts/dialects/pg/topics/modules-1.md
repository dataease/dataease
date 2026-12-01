# 随发行版的可选模块 · amcheck 至 pgcrypto

> 区分核心函数、已安装扩展、可选索引、诊断与服务器模块时读。

本机业务库 17.12 中仅 plpgsql 1.0 已启用。安装文件可用与“当前数据库已经启用”是不同状态。使用扩展前先读取 `SELECT extname,extversion FROM pg_catalog.pg_extension ORDER BY extname`，并确认 extension schema、search_path、角色权限和启动设置。建扩展属于管理员变更。

## amcheck

amcheck 1.4。需要指定关系的适当权限。可能长时间扫描并加锁。仅用于管理员请求的完整性检查。普通业务汇总不需读取物理结构。 SQL 示例见 `ext-amcheck`。 [官方模块说明](https://www.postgresql.org/docs/17/amcheck.html)

## auth_delay

认证失败后的服务端延迟模块。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/auth-delay.html)

## auto_explain

按服务配置记录慢查询计划。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/auto-explain.html)

## basebackup_to_shell

向系统命令交付基础备份。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/basebackup-to-shell.html)

## basic_archive

WAL 归档实现。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/basic-archive.html)

## bloom

bloom 1.0。只提供索引访问方法。查询由优化器决定是否使用索引。 [官方模块说明](https://www.postgresql.org/docs/17/bloom.html)

## btree_gin

btree_gin 1.3。提供 GIN 操作符类供索引使用。 [官方模块说明](https://www.postgresql.org/docs/17/btree-gin.html)

## btree_gist

btree_gist 1.7。该扩展同时提供索引支持和可直接在查询中使用的 <-> 距离运算符，支持的类型和结果单位见重载。 SQL 示例见 `ext-btree-gist`。 [官方模块说明](https://www.postgresql.org/docs/17/btree-gist.html)

## citext

citext 1.6。citext 根据数据库区域折叠大小写。与 text 混用时明确两边类型和 search_path，避免解析到区分大小写的重载。 SQL 示例见 `ext-citext`。 [官方模块说明](https://www.postgresql.org/docs/17/citext.html)

## cube

cube 1.5。cube 坐标使用 float8。<-> 求欧氏距离，<#> 用各维差绝对值之和，<=> 用最大单维差。-> 按维取坐标，~> 对区间端点排序。 SQL 示例见 `ext-cube`。 [官方模块说明](https://www.postgresql.org/docs/17/cube.html)

## dblink

dblink 1.2。远程查询另有连接、凭据、权限及副作用边界。现有连接状态可按权限读取。业务数据集只访问已授权数据源。 SQL 示例见 `ext-dblink`。 [官方模块说明](https://www.postgresql.org/docs/17/dblink.html)

## dict_int

dict_int 1.0。需要配置相应全文搜索词典。通过 to_tsvector 或 ts_lexize 使用该词典，内部 init/lexize 回调由服务器调用。 例如 `SELECT ts_lexize('intdict','40865854')`，默认最大长度 6 时返回 {408658}。 [官方模块说明](https://www.postgresql.org/docs/17/dict-int.html)

## dict_xsyn

dict_xsyn 1.0。需要服务器词典文件与已配置词典，通过全文检索配置展开同义词。 例如 `SELECT ts_lexize('xsyn','supernova')`，配置发行包 xsyn_sample 规则并保留原词与同义词时返回 {supernova,sn,sne,1987a}。 [官方模块说明](https://www.postgresql.org/docs/17/dict-xsyn.html)

## earthdistance

earthdistance 1.2。依赖 cube。ll_to_earth 接受纬度、经度（度），earth_distance 按 earth() 的半径计算大圆弧长，默认米。基于 point 的 <@> 以英里返回，两种表示的坐标顺序不同。 SQL 示例见 `ext-earthdistance`。 [官方模块说明](https://www.postgresql.org/docs/17/earthdistance.html)

## file_fdw

file_fdw 1.0。预先创建并授权的 foreign table 才能以 SELECT 读取。handler 与 validator 属于 FDW 机制，普通查询不直接调用。 例如 `SELECT sku FROM demo_catalog_file ORDER BY sku LIMIT 2`，已配置可读文件外部表 demo_catalog_file 且含 sku 列时，返回前两个编号。 [官方模块说明](https://www.postgresql.org/docs/17/file-fdw.html)

## fuzzystrmatch

fuzzystrmatch 1.2。Levenshtein 度量编辑成本，Soundex 和 Metaphone 等按发音编码，适配语言取决于算法。 SQL 示例见 `ext-fuzzystrmatch`。 [官方模块说明](https://www.postgresql.org/docs/17/fuzzystrmatch.html)

## hstore

hstore 1.8。hstore 的键为 text，值可为 NULL。exist 检验键存在，defined 还要求其值非空。-> 按键或键数组取值，@> 检查包含，|| 合并。 SQL 示例见 `ext-hstore-1`、`ext-hstore-2`。 [官方模块说明](https://www.postgresql.org/docs/17/hstore.html)

## intagg

intagg 1.1。旧版兼容扩展。int_array_aggregate 收集值，int_array_enum 逐元素返回行。 SQL 示例见 `ext-intagg`。 [官方模块说明](https://www.postgresql.org/docs/17/intagg.html)

## intarray

intarray 1.5。仅针对不含 NULL 的 integer[]。支持交集、并集、删除、排序及 query_int 查询。uniq 相邻去重，配合 sort 可全局去重。 SQL 示例见 `ext-intarray`。 [官方模块说明](https://www.postgresql.org/docs/17/intarray.html)

## isn

isn 1.2。isbn/isbn13、ismn/ismn13、issn/issn13、ean13 与 upc 解析、验证并转换编号。输入需符合长度及校验码。isn_weak() 可查询弱校验设置，设置重载会修改会话。 SQL 示例见 `ext-isn-1`、`ext-isn-2`。 [官方模块说明](https://www.postgresql.org/docs/17/isn.html)

## lo

lo 1.1。lo_oid 提取引用的大对象 OID。lo_manage 是触发器回调。读取大对象须有相应访问权。 SQL 示例见 `ext-lo`。 [官方模块说明](https://www.postgresql.org/docs/17/lo.html)

## ltree

ltree 1.3。ltree 路径按点分隔，@> 判祖先或相同路径，<@ 判后代或相同路径。lquery 为层级通配模式，ltxtquery 为标签全文查询。数组重载与 ? 开头的取首匹配操作符返回类型不同。 SQL 示例见 `ext-ltree-1`、`ext-ltree-2`。 [官方模块说明](https://www.postgresql.org/docs/17/ltree.html)

## pageinspect

pageinspect 1.12。按表、访问方法、页号解释物理页，需要高权限。只针对明确授权的管理员诊断，数据布局随版本而异。 SQL 示例见 `ext-pageinspect-1`、`ext-pageinspect-2`、`ext-pageinspect-3`。 [官方模块说明](https://www.postgresql.org/docs/17/pageinspect.html)

## passwordcheck

创建或变更密码时的检查钩子。基线数据库未启用。普通分析查询没有可直接调用的标量入口。 [官方模块说明](https://www.postgresql.org/docs/17/passwordcheck.html)

## pg_buffercache

pg_buffercache 1.5。查询时各缓冲槽状态可变化。需要监控权限。驱逐缓存属于状态变更。 SQL 示例见 `ext-pg-buffercache`。 [官方模块说明](https://www.postgresql.org/docs/17/pgbuffercache.html)

## pgcrypto

pgcrypto 1.3。需要提供该模块的 OpenSSL 构建，具体算法受库与服务配置影响。digest 返回 bytea，展示用 encode。涉及密钥的实参仅来自已授权的数据流，勿把真实机密嵌入查询文本。 SQL 示例见 `ext-pgcrypto`。 [官方模块说明](https://www.postgresql.org/docs/17/pgcrypto.html)

PostgreSQL 17.12，2026-12-01 核对。[附录 F](https://www.postgresql.org/docs/17/contrib.html)
