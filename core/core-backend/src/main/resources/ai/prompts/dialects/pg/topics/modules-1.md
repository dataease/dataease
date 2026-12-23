# 随发行版的可选模块 · amcheck 至 pgcrypto

> 核对扩展可用性、已安装版本，或区分可选索引、诊断与服务器模块时读。

PostgreSQL 17 可用 `SELECT name, default_version, installed_version FROM pg_catalog.pg_available_extensions ORDER BY name` 核对当前服务器可安装的扩展。返回行中的 `installed_version` 为 NULL 表示当前数据库尚未安装。当前库已安装的名称和版本见 `pg_catalog.pg_extension`。仅靠库中的扩展清单无法判断服务器预加载模块的状态。

按实际扩展版本、对象所在模式、搜索路径和执行权限选择函数。安装扩展和调整预加载配置属于管理员操作。上述目录查询用于 SQL 编辑器；计算字段按已绑定字段和公式编辑器支持的函数校验。

## amcheck

amcheck 1.4。需要指定关系的适当权限。可能长时间扫描并加锁。仅用于管理员请求的完整性检查。普通业务汇总不需读取物理结构。 SQL 示例见 `ext-amcheck`。

## auth_delay

认证失败后的服务端延迟模块。普通分析查询没有可直接调用的标量入口。

## auto_explain

按服务配置记录慢查询计划。普通分析查询没有可直接调用的标量入口。

## basebackup_to_shell

向系统命令交付基础备份。普通分析查询没有可直接调用的标量入口。

## basic_archive

WAL 归档实现。普通分析查询没有可直接调用的标量入口。

## bloom

bloom 1.0。只提供索引访问方法。查询由优化器决定是否使用索引。

## btree_gin

btree_gin 1.3。提供 GIN 操作符类供索引使用。

## btree_gist

btree_gist 1.7。该扩展同时提供索引支持和可直接在查询中使用的 <-> 距离运算符，支持的类型和结果单位见重载。 SQL 示例见 `ext-btree-gist`。

## citext

citext 1.6。citext 根据数据库区域折叠大小写。与 text 混用时明确两边类型和 search_path，避免解析到区分大小写的重载。 SQL 示例见 `ext-citext`。

## cube

cube 1.5。cube 坐标使用 float8。<-> 求欧氏距离，<#> 用各维差绝对值之和，<=> 用最大单维差。-> 按维取坐标，~> 对区间端点排序。 SQL 示例见 `ext-cube`。

## dblink

dblink 1.2。远程查询另有连接、凭据、权限及副作用边界。现有连接状态可按权限读取。业务数据集只访问已授权数据源。 SQL 示例见 `ext-dblink`。

## dict_int

dict_int 1.0。需要配置相应全文搜索词典。通过 to_tsvector 或 ts_lexize 使用该词典，内部 init/lexize 回调由服务器调用。 例如 `SELECT ts_lexize('intdict','40865854')`，默认最大长度 6 时返回 {408658}。

## dict_xsyn

dict_xsyn 1.0。需要服务器词典文件与已配置词典，通过全文检索配置展开同义词。 例如 `SELECT ts_lexize('xsyn','supernova')`，配置发行包 xsyn_sample 规则并保留原词与同义词时返回 {supernova,sn,sne,1987a}。

## earthdistance

earthdistance 1.2。依赖 cube。ll_to_earth 接受纬度、经度（度），earth_distance 按 earth() 的半径计算大圆弧长，默认米。基于 point 的 <@> 以英里返回，两种表示的坐标顺序不同。 SQL 示例见 `ext-earthdistance`。

## file_fdw

file_fdw 1.0。预先创建并授权的 foreign table 才能以 SELECT 读取。handler 与 validator 属于 FDW 机制，普通查询不直接调用。 例如 `SELECT sku FROM demo_catalog_file ORDER BY sku LIMIT 2`，已配置可读文件外部表 demo_catalog_file 且含 sku 列时，返回前两个编号。

## fuzzystrmatch

fuzzystrmatch 1.2。Levenshtein 度量编辑成本，Soundex 和 Metaphone 等按发音编码，适配语言取决于算法。 SQL 示例见 `ext-fuzzystrmatch`。

## hstore

hstore 1.8。hstore 的键为 text，值可为 NULL。exist 检验键存在，defined 还要求其值非空。-> 按键或键数组取值，@> 检查包含，|| 合并。 SQL 示例见 `ext-hstore-1`、`ext-hstore-2`。

## intagg

intagg 1.1。旧版兼容扩展。int_array_aggregate 收集值，int_array_enum 逐元素返回行。 SQL 示例见 `ext-intagg`。

## intarray

intarray 1.5。仅针对不含 NULL 的 integer[]。支持交集、并集、删除、排序及 query_int 查询。uniq 相邻去重，配合 sort 可全局去重。 SQL 示例见 `ext-intarray`。

## isn

isn 1.2。isbn/isbn13、ismn/ismn13、issn/issn13、ean13 与 upc 解析、验证并转换编号。输入需符合长度及校验码。isn_weak() 可查询弱校验设置，设置重载会修改会话。 SQL 示例见 `ext-isn-1`、`ext-isn-2`。

## lo

lo 1.1。lo_oid 提取引用的大对象 OID。lo_manage 是触发器回调。读取大对象须有相应访问权。 SQL 示例见 `ext-lo`。

## ltree

ltree 1.3。ltree 路径按点分隔，@> 判祖先或相同路径，<@ 判后代或相同路径。lquery 为层级通配模式，ltxtquery 为标签全文查询。数组重载与 ? 开头的取首匹配操作符返回类型不同。 SQL 示例见 `ext-ltree-1`、`ext-ltree-2`。

## pageinspect

pageinspect 1.12。按表、访问方法、页号解释物理页，需要高权限。只针对明确授权的管理员诊断，数据布局随版本而异。 SQL 示例见 `ext-pageinspect-1`、`ext-pageinspect-2`、`ext-pageinspect-3`。

## passwordcheck

创建或变更密码时的检查钩子。普通分析查询没有可直接调用的标量入口。

## pg_buffercache

pg_buffercache 1.5。查询时各缓冲槽状态可变化。需要监控权限。驱逐缓存属于状态变更。 SQL 示例见 `ext-pg-buffercache`。

## pgcrypto

pgcrypto 1.3。需要提供该模块的 OpenSSL 构建，具体算法受库与服务配置影响。digest 返回 bytea，展示用 encode。涉及密钥的实参仅来自已授权的数据流，勿把真实机密嵌入查询文本。 SQL 示例见 `ext-pgcrypto`。
