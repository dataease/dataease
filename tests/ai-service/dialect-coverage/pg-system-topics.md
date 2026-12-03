# PostgreSQL、KingbaseES、GaussDB 的版本、系统信息与扩展可用性

同样是“当前库能不能用这个函数”，PostgreSQL 需要分别检查服务器可安装的扩展、本库安装版本、对象模式和执行权限。KingbaseES 的同类权限函数与 `sys_*` 元数据接口收在 V8 综合函数页中。GaussDB 集中式 V2.0-8.x 另分会话、配置、模型和安全函数，并对部分写法限定兼容模式。以下 50 个产品与专题组合分别保留原产品正文。共享一个函数名不足以复用整篇的权限、签名、返回类型、版本条件和示例。各篇均未引用年月模板。

单源 SQL 和计算字段助手在 KingbaseES、GaussDB 的任何实例模式下都优先起草 PostgreSQL 写法。遇错先尝试能满足同一需求的 PostgreSQL 表达式，确实无法满足后才按实际版本和已确认的模式考虑专用语法。目录诊断 SQL 在原生 SQL 编辑器执行，计算字段按实际可绑定字段及受支持公式校验。跨源画布执行 Calcite。

## PostgreSQL 17.12

标为「修订」的行列出本次补充。「保留」表示核对后沿用该产品正文。每行列一个有代表性的产品证据，完整的签名、目录 OID 和扩展版本可查固定版本的逐项索引。[17.12 来源说明](pg-17.12.md) · [逐项索引](pg-17.12.tsv)

| 专题 ID | 结论及适用范围 | PostgreSQL 来源 |
| --- | --- | --- |
| `ext-amcheck` | 修订。1.4 检查堆或 B-tree，默认限超级用户，其他角色需函数 EXECUTE。健康堆可返回零行，扫描或锁等待属于管理员诊断。 | [amcheck](https://www.postgresql.org/docs/17/amcheck.html) |
| `ext-dblink` | 保留。1.2 仅列已有远端连接的状态查询；新建连接或发送远端命令需另行授权。 | [dblink](https://www.postgresql.org/docs/17/dblink.html) |
| `ext-pageinspect-1` | 保留。1.12 仅超级用户，BRIN 与 B-tree 的结果取决于访问方法、页型和实际块号。 | [pageinspect](https://www.postgresql.org/docs/17/pageinspect.html) |
| `ext-pageinspect-2` | 保留。1.12 堆页、页头与 FSM，要求超级用户、有效堆块及已分配的对应分支。 | [堆页及空闲空间](https://www.postgresql.org/docs/17/pageinspect.html) |
| `ext-pageinspect-3` | 保留。1.12 GIN、GiST、hash 的函数需要匹配的索引与页面，沿用超级用户限制。 | [索引页函数](https://www.postgresql.org/docs/17/pageinspect.html) |
| `ext-pg-buffercache` | 修订。1.5 读共享缓冲区，说明默认 pg_monitor 权限和采样期间的变化；驱逐缓存会改变状态。 | [pg_buffercache](https://www.postgresql.org/docs/17/pgbuffercache.html) |
| `ext-pg-freespacemap` | 修订。1.2 读 FSM 估计值，给出默认 pg_stat_scan_tables 权限。 | [pg_freespacemap](https://www.postgresql.org/docs/17/pgfreespacemap.html) |
| `ext-pg-stat-statements` | 修订。1.11 的慢查询统计要求预加载、有效查询 ID 和本库扩展；他人查询文本与 ID 需额外权限。 | [pg_stat_statements](https://www.postgresql.org/docs/17/pgstatstatements.html) |
| `ext-pg-visibility` | 修订。1.2 用 pg_stat_scan_tables 默认读可见性图。截断映射会改变状态。 | [pg_visibility](https://www.postgresql.org/docs/17/pgvisibility.html) |
| `ext-pg-walinspect` | 修订。1.1 中的只读解码函数默认需要 pg_read_server_files 权限，还要有有效 LSN 和仍保留的 WAL。 | [pg_walinspect](https://www.postgresql.org/docs/17/pgwalinspect.html) |
| `ext-pgcrypto` | 保留。1.3 依赖 OpenSSL，digest 返回 bytea，转十六进制用 encode。与 GaussDB 的 gs_digest 返回类型不同。 | [pgcrypto](https://www.postgresql.org/docs/17/pgcrypto.html) |
| `ext-pgrowlocks` | 修订。1.2 逐行扫描，结果随并发变化；默认包括超级用户、pg_stat_scan_tables 或对目标表有 SELECT 的用户。 | [pgrowlocks](https://www.postgresql.org/docs/17/pgrowlocks.html) |
| `ext-pgstattuple` | 修订。1.5 默认 pg_stat_scan_tables，精确扫描和近似统计有不同开销，索引类型需匹配。 | [pgstattuple](https://www.postgresql.org/docs/17/pgstattuple.html) |
| `ext-postgres-fdw` | 保留。1.1 查询已有外部表和连接信息。服务器、用户映射及两端权限由现有配置提供。 | [postgres_fdw](https://www.postgresql.org/docs/17/postgres-fdw.html) |
| `ext-sslinfo` | 保留。1.2 的 TLS 和证书属性取决于支持 SSL 的构建、本连接的加密和客户端证书，部分字段可为 NULL。 | [sslinfo](https://www.postgresql.org/docs/17/sslinfo.html) |
| `modules-1` | 修订。amcheck 至 pgcrypto 的发行模块中有预加载钩子、索引方法和可安装扩展；按可用、已安装、可执行分步确认。 | [附录 F](https://www.postgresql.org/docs/17/contrib.html) · [可安装扩展视图](https://www.postgresql.org/docs/17/view-pg-available-extensions.html) |
| `modules-2` | 修订。pg_freespacemap 至 xml2 分别保留预加载、事务钩子、远端映射及查询入口的条件。 | [附录 F](https://www.postgresql.org/docs/17/contrib.html) · [本库扩展目录](https://www.postgresql.org/docs/17/catalog-pg-extension.html) |
| `operators-info` | 修订。复合记录的星号比较符比较内部二进制表示。LSN 差和 ACL 包含各有不同类型签名。 | [复合类型比较](https://www.postgresql.org/docs/17/functions-comparisons.html) · [操作符目录][operator] |
| `ref-admin-1` | 保留。current_setting 是会话配置读数，存储大小和 WAL 位置受关系、主备状态及授权限制。 | [管理函数][admin] |
| `ref-admin-2` | 保留。peek 读取而不推进已有逻辑复制槽，分区层级和服务器文件各按对象及既有权限核对。 | [管理函数][admin] |
| `ref-admin-3` | 保留。pg_relation_size 按指定分支计字节，复制源进度示例以 false 读取，文件读数限获准对象。 | [管理函数][admin] |
| `ref-admin-4` | 保留。pg_total_relation_size 包含索引，pg_wal_lsn_diff 计算位置间的字节差，WAL 文件名映射依引擎。 | [数据库对象大小与 WAL][admin] |
| `ref-extra-1` | 保留。数据库编码、大对象只读访问、列可更新性、序列参数混在同一核心目录；分别要求对应对象和权限。 | [引导函数目录][proc] |
| `ref-info-1` | 修订。区分当前有效角色与会话用户；同篇列有当前库、搜索路径、列和库访问权限。 | [会话与权限][info] |
| `ref-info-2` | 保留。has_table_privilege 与模式、函数、服务器等对象使用各自的权限名，用户参数可省。 | [权限查询][info] |
| `ref-info-3` | 修订。icu_unicode_version 在未构建 ICU 支持时为 NULL；同篇还含后端阻塞 PID 和网络地址。 | [系统信息][info] |
| `ref-info-4` | 保留。按对象 OID 读取函数签名、结果和定义，快照或控制文件入口另需核对权限。 | [目录与控制信息][info] |
| `ref-info-5` | 保留。pg_get_viewdef 重建视图的查询文本；另含索引、规则、触发器及角色判断。 | [系统目录信息][info] |
| `ref-info-6` | 保留。pg_input_is_valid 按目标类型的输入函数检查，快照、JIT 与索引属性各查对应对象。 | [系统信息][info] |
| `ref-info-7` | 保留。pg_typeof 查表达式类型，row_security_active 依当前角色和上下文，WAL 摘要有版本和保留条件。 | [系统信息][info] |
| `ref-info-8` | 修订。SESSION_USER 是会话用户，SYSTEM_USER 是认证方法和身份且可为 NULL；to_reg* 名称查找另有专门签名。 | [会话与目录][info] |
| `ref-info-9` | 修订。version() 是服务器构建字符串；数值比较用 server_version_num，unicode_version() 报告 PostgreSQL 内置版本。 | [版本和系统信息][info] |
| `ref-sequence` | 保留。currval 和 lastval 只读当前会话已分配的值，尚未使用相应序列时会报错。 | [序列函数](https://www.postgresql.org/docs/17/functions-sequence.html) |
| `ref-statistics` | 保留。pg_mcv_list_items 读取既有的多列常见值统计，结果为采样频率。 | [统计信息函数](https://www.postgresql.org/docs/17/functions-statistics.html) |
| `ref-stats-1` | 修订。区分 pg_available_extensions() 返回的可安装条目与同名视图的 installed_version；游标和锁另有专门视图。 | [可安装扩展视图](https://www.postgresql.org/docs/17/view-pg-available-extensions.html) · [函数目录][proc] |
| `ref-stats-2` | 保留。后端活动、已准备事务及会话设置按可见性读取；活动查询数据受当前角色限制。 | [统计视图][stats] · [函数目录][proc] |
| `ref-stats-3` | 保留。后端等待事件、缓冲命中、检查点计数及重置时间各有统计口径，按公开视图列读取。 | [统计视图][stats] · [函数目录][proc] |
| `ref-stats-4` | 保留。数据库死锁、恢复冲突、会话时间及 I/O 计时有不同单位及采集条件。 | [数据库统计][stats] · [函数目录][proc] |
| `ref-stats-5` | 保留。数据库提交/回滚与函数累计耗时归属不同对象，需区分累计值及重置时间。 | [数据库和函数统计][stats] · [函数目录][proc] |
| `ref-stats-6` | 保留。表活元组估计、维护时间、IO、订阅和运行中操作的进度依赖不同统计视图。 | [统计视图][stats] · [函数目录][proc] |
| `ref-stats-7` | 保留。WAL、表和当前事务的函数扫描计数分列，事务内变更与全局累计含义不同。 | [统计视图][stats] · [函数目录][proc] |
| `ref-stats-8` | 保留。当前事务内的元组更新与 pg_timezone_names 的时区清单分开读取。 | [函数目录][proc] · [时区名称](https://www.postgresql.org/docs/17/view-pg-timezone-names.html) |

模块总览中的文字、全文检索专题由 1023304 核对（citext、fuzzystrmatch、pg_trgm、unaccent）。intagg 归 1023305；集合、空间和结构化类型的 btree_gist、cube、earthdistance、hstore、intarray、isn、lo、ltree、seg、uuid-ossp、xml2 归 1023306；tablefunc、tsm_system_rows、tsm_system_time 归 1023301。附录中仅提供服务器钩子或访问方法的模块继续在总览标注前提。[模块与详细专题映射](pg-17.12.md)

## KingbaseES 与 GaussDB

| 产品与专题 ID | 结论及适用范围 | 产品来源 |
| --- | --- | --- |
| KingbaseES `ref-builtins-3` | 修订。V8 的 has_database_privilege 检查库的 CONNECT 权限，has_package_privilege 等检查特定对象；同一综合页还含不同种类的内置函数。 | [库权限](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#has-database-privilege) · [逐项索引](kingbase.tsv) |
| KingbaseES `ref-builtins-6` | 修订。sys_get_viewdef 读视图定义；SYS_GUID 的返回类型由 V8 实例配置决定。移除用于配置生效的示例；同名查询函数在实测 V9 的两种模式均未找到。 | [视图定义](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#sys-get-viewdef) · [SYS_GUID](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#sys-guid) |
| GaussDB `constants` | 保留。集中式主指南明确 CURRENT_CATALOG、CURRENT_USER、SESSION_USER 和 NULL 等常量，同篇含 SYSDATE 的兼容条件。 | [常量与宏](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0354.html) |
| GaussDB `session` | 修订。版本和会话身份优先按 version()、current_database() 等确定；gs_deployment() 为产品专有部署信息，database() 另限 B 模式 5.7/s1。 | [会话信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2051.html) |
| GaussDB `setting` | 修订。集中式指南确认 current_setting(setting_name) 返回 text；只读核对 sql_compatibility，设置参数属管理操作。 | [配置设置函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0382.html) |
| GaussDB `predict` | 保留。PREDICT BY 要有现成模型、已授权的特征和训练时的特征顺序；预测是原生 SQL 用法。 | [PREDICT BY](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0662.html) |
| GaussDB `prediction` | 保留。gs_explain_model(text) 返回已训练模型的说明，取决于模型名、实例功能和访问权限。 | [AI 特性函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0404.html) |
| GaussDB `security` | 保留。gs_digest 返回十六进制 text，手册的三参 AES 函数只在 B 模式可用，签名及算法不能直接套用 pgcrypto。 | [安全函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2047.html) |

GaussDB 兼容附表中的 current_database、current_setting 等名称有本产品会话或配置章节作为第二来源。database()、三参 AES 和按模型预测还需分别确认兼容参数或已有模型。pg_stat_get_bgwriter_stat_reset_time、pg_stat_get_wal_receiver 和 pg_extension_config_dump 在逐项索引中只有附表名称，签名、模式或可用性仍待核，未列入给作者的运行时建议。[兼容附表](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2064.html) · [原产品逐项对照](gaussdb.tsv)

## 版本与验证范围

- PostgreSQL 17.12 同一库中，plpgsql 的可安装、已安装版本均为 1.0，pgcrypto 1.3 和 pg_stat_statements 1.11 的 installed_version 均为 NULL；虚构扩展名返回零行。内置 Unicode 为 15.1，ICU 使用 15.0。以 1 和 1.0 两个 numeric 值构成的记录按 `=` 相等，按 `*=` 不等。各诊断扩展的版本、签名和默认授权以固定发行版手册及目录为据。
- 通过 DataEase 原生 SQL 预览，KingbaseES V009R001C010 的 PG、SQL Server 两种模式均可读取会话信息、兼容模式和本库连接权限；两者均报告找不到无参 sys_guid()。V8 手册保留其条件，V8 实例仍待复核。openGauss 5.0.0 A 的会话信息与兼容设置可读。商业 GaussDB 集中式 V2.0-8.x 的模式专用函数、模型及结果仍由原实施票 1023250 补验。
- 两个助手的受控生产场景通过业务词或函数名检索并读取上表各篇，覆盖版本已知、未知及跨源切换。计算字段工具对 VERSION()、CURRENT_SETTING 和 HAS_DATABASE_PRIVILEGE 均返回 unsupported_formula_function。作者可在原生 SQL 查询中确认这些元数据。

[proc]: https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat
[operator]: https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat
[info]: https://www.postgresql.org/docs/17/functions-info.html
[admin]: https://www.postgresql.org/docs/17/functions-admin.html
[stats]: https://www.postgresql.org/docs/17/monitoring-stats.html
