# 数据集助手方言参考索引

SQL 编辑器和计算字段编辑器使用当前查询的执行方言检索专题。下表按 DataEase 数据源类型或执行方式列出资料基线、对应的官方来源对照及验证说明。跨源查询选用 Calcite。桌面 H2 还需要遵守桌面数据引擎的兼容模式。

单源数据集生成 SQL 时也会使用 DataEase 自维护的 Calcite 方言类。各连接器实际选择哪个类、哪些写法随数据库版本变化、用户自定义 SQL 如何执行，见[单源方言实现与版本对照](calcite-de-single-source.md)。

两个编辑器在打开单源连接时取得服务端版本。SQL Server 另提供当前数据库的兼容级别。两项独立取值，未知项写为 `null`。首轮提示、专题搜索和正文读取共用这次取得的信息。下表列出各方言文档的资料基线。

| 使用不同正文的专题 | 选择条件 |
| --- | --- |
| Oracle `pagination` | 12c 以前给出行号分页，12c 起给出 OFFSET/FETCH。 |
| SQL Server `pagination` | 按引擎版本区分 2012 以前与 2012 起的分页写法。 |
| SQL Server `compatibility`、`sources`、`json-xml` | 按当前库兼容级别给出适用示例。OPENJSON 的门槛是 130，GENERATE_SERIES 的门槛是 160。 |
| ClickHouse `date` | 按 23.4 前后的默认行为区分 formatDateTime 的分钟和月份名。 |

缺少对应信息时返回列明适用条件的通用正文。其他专题仍按各自资料基线使用。内置版本差异放在对应方言的 `variants/<版本范围>/<原专题 ID>.md`，仅替换有差异的专题。跨源 Calcite 和插件继续使用各自发布的文档。[双编辑器版本选择回归](../EditorDialectProfileRegression.java)

| 数据源类型或执行方式 | 资料基线与核对说明 |
| --- | --- |
| mysql | [MySQL 8.0.46](mysql-8.0.46.md) |
| pg | [PostgreSQL 17.12](pg-17.12.md) |
| 跨源查询 | [DataEase 定制 Calcite 1.35.40-de](calcite-1.35.40-de.md) |
| mariadb | [MariaDB 13.0.2](mariadb-13.0.2.md) |
| TiDB | [TiDB 8.5.8](tidb-8.5.8.md) |
| oracle | [Oracle Database 19c](oracle-guide.md) |
| sqlServer | [SQL Server 2022，兼容级别 160](sqlserver-2022.md) |
| db2 | [IBM Db2 LUW 11.5](db2-11.5.md) |
| kingbase | [KingbaseES V8 资料及 V9 双模式实测](kingbase-guide.md) |
| gaussdb | [GaussDB 集中式 V2.0-8.x](gaussdb.md) |
| mongo | [MongoDB Connector for BI，mongosqld 的 2.2 SQL 支持清单](mongo-guide.md) |
| doris | [Apache Doris 3.x](doris-3.x.md) |
| impala | [Apache Impala 4.5.0](impala-4.5.0.md) |
| StarRocks | [StarRocks 3.5](starrocks-3.5.md) |
| ck | [ClickHouse 26.11](ck-guide.md) |
| es | [Elasticsearch SQL 8.17](es-guide.md) |
| redshift | [Amazon Redshift](redshift-guide.md) |
| h2 | [桌面 H2 2.2.220，MODE=MySQL](../../../docs/ai/h2-dialect.md) |

MySQL、MariaDB、TiDB、StarRocks 和 MongoDB BI 的单源外层查询共用 `MysqlSqlDialect.DEFAULT`。PostgreSQL、KingbaseES 和 GaussDB 共用 `PostgresqlSqlDialect.DEFAULT`。同组可以参考相同的宿主分页和引用标识符规则。具体产品的函数、版本门槛和返回值查该连接器的专题。例如 MongoDB BI 的 `VERSION()` 返回 MySQL 协议兼容号。KingbaseES 和 GaussDB 助手默认按 PostgreSQL 方言生成，实例采用其他兼容模式时沿用这一规则，实际可执行的表达式由实例决定。[Provider.getDialect](../../../sdk/extensions/extensions-datasource/src/main/java/io/dataease/extensions/datasource/provider/Provider.java#L251-L283) · [单源渲染与原生 SQL](calcite-de-single-source.md)

MySQL 与 TiDB 的 `string-length` 专题可以共用相同的例子。在 UTF-8 下，`CHAR_LENGTH('订单')` 为 2，`LENGTH('订单')` 为 6。复用年月分组时还要核对结果类型。MariaDB 与 TiDB 的示例返回 `YYYY-MM` 文本，StarRocks 的示例返回月初日期。[MySQL 字符长度](../../../core/core-backend/src/main/resources/ai/prompts/dialects/mysql/topics/string-length.md) · [TiDB 对照](tidb-8.5.8.md) · [StarRocks 实测](starrocks-3.5.md)

每份说明列出采用的厂商版本或文档快照。逐项对照表可从函数名、别名或语法项定位到专题 ID；同一函数的多个重载和多个官方来源可以占用多行。需要确认某种写法能否执行时，分别核对查询入口、数据库版本和会话模式，以及数据类型和组件前提。

数据集 SQL 可以使用数据源的原生查询语法。计算字段草稿另经字段绑定和公式校验，手动预览再交给实际查询引擎。[双编辑器方言回归](../DatasetSqlDialectRegression.java) 验证当前引擎的检索、正文读回和受支持公式的字段绑定。[计算字段预览回归](../CalcFieldPreviewRegression.java) 检查支持与拒绝路径、SQL 编译和预览结果。
