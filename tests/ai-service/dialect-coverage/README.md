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

MySQL、MariaDB、TiDB、StarRocks 和 MongoDB BI 的单源外层查询共用 `MysqlSqlDialect.DEFAULT`。PostgreSQL、KingbaseES 和 GaussDB 共用 `PostgresqlSqlDialect.DEFAULT`。同组可以参考相同的宿主分页和引用标识符规则。具体产品的函数、版本门槛和返回值查该连接器的专题。例如 MongoDB BI 的 `VERSION()` 返回 MySQL 协议兼容号。KingbaseES 和 GaussDB 在任何兼容模式下都优先采用 PostgreSQL 语法。遇到问题先选取能在当前实例执行的等价 PostgreSQL 写法，仍无法解决时，再按已确认的实例版本和模式尝试专用语法。[Provider.getDialect](../../../sdk/extensions/extensions-datasource/src/main/java/io/dataease/extensions/datasource/provider/Provider.java#L251-L283) · [单源渲染与原生 SQL](calcite-de-single-source.md)

MySQL 与 TiDB 的 `string-length` 专题共用同一篇正文。在 `utf8mb4` 下，`CHAR_LENGTH('订单')` 为 2，`LENGTH('订单')` 为 6。复用年月分组时还要核对结果类型。MariaDB 与 TiDB 的示例返回 `YYYY-MM` 文本，StarRocks 的示例返回月初日期。[字符长度共享正文](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/string-length.md) · [TiDB 对照](tidb-8.5.8.md) · [StarRocks 实测](starrocks-3.5.md)

每份说明列出采用的厂商版本或文档快照。逐项对照表可从函数名、别名或语法项定位到专题 ID；同一函数的多个重载和多个官方来源可以占用多行。需要确认某种写法能否执行时，分别核对查询入口、数据库版本和会话模式，以及数据类型和组件前提。

## 按业务问题查找逐篇维护结论

MySQL、MongoDB BI、StarRocks、TiDB 和 MariaDB 共 154 个产品与专题 ID 组合，PostgreSQL、KingbaseES 和 GaussDB 共 241 个。下表按问题指向每篇的处理依据、产品条件与验证范围。自然月专题另外覆盖这 8 个产品的年月模板。

| MySQL 组 | PostgreSQL 组 |
| --- | --- |
| [字符长度、编码与文本](mysql-text-topics.md) | 连接模式与生成规则：[PostgreSQL](pg-17.12.md)、[KingbaseES](kingbase-guide.md)、[GaussDB](gaussdb.md) |
| [名称引用、联表与分页](mysql-query-structure.md) | [名称引用、联表与分页](pg-relational-topics.md) |
| [自然月、日期与时间边界](mysql-date-topics.md) | [自然月、日期与时区](pg-date-topics.md) |
| [类型、数值和空值](mysql-numeric-topics.md) | [类型、数值和空值](pg-numeric-topics.md) |
| [分组、排名与累计](mysql-aggregate-topics.md) | [文本、模式匹配与全文检索](pg-text-topics.md) |
| [JSON、数组与集合](mysql-json-collections.md) | [分组、窗口与统计](pg-aggregate-topics.md) |
| [空间、向量与近似统计](mysql-spatial-topics.md) | [JSON、XML、集合与专用类型](pg-specialized-topics.md) |
| [版本、会话与可选能力](mysql-session-topics.md) | [版本、系统信息与扩展](pg-system-topics.md) |

## 跨数据库复用专题

各库保留自己的专题 ID、检索条件和产品差异。在上面的逐篇对照表中，“独立”指该库保留自己的专题入口。多个入口可以在同一份规则或示例后分别补充差异。即便专题 ID 不同，也可以选用同一段。两个助手检索和读取的都是展开后的当前产品专题。

| 哪些产品共用 | 改一处会一起生效的内容举例 |
| --- | --- |
| [MySQL 组](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/mysql) 五库 | 物理名称引用、稳定分页、有效日期的自然月分组、计数、条件表达式和字符长度的共同写法。MongoDB BI 另说明带点的映射列名和展开后的行粒度。 |
| MySQL、TiDB、MariaDB、MongoDB BI | [年月文本表达式](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/mysql/month-bucket.sql)。StarRocks 在自己的模板中返回月初日期。 |
| MySQL、TiDB、MariaDB、StarRocks | 左连接、窗口排名、集合运算中的共同写法。MongoDB BI 另按连接器可用语法和行映射说明。 |
| MySQL、TiDB、MariaDB | 游标翻页、别名引用、递归查询和子查询中的共同写法。 |
| MySQL、TiDB | 日期运算、数值、文本、窗口和 JSON 等专题中的共同部分。零月结果、函数版本和返回类型等差异留在各库。 |
| [PostgreSQL 组](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/pg) 三库 | 双引号引用、分页、每组首行、联表、年月及时区、空值处理、聚合窗口、JSON 路径和 XPath 等写法。 |
| KingbaseES、GaussDB | 行列转换的条件聚合与拆列示例。[优先 PostgreSQL 的规则](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/pg/postgresql-first.md)同时用于两个助手的首轮提示和引用它的专题。 |

整篇内容相同时，各库用 `{{shared}}` 选用[同 ID 的完整专题](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared)。整篇也能引用组内片段。产品或版本特有的内容写在对应专题或版本正文里。

修改一段之前，在方言目录搜索它的完整引用标记。例如搜索 `{{shared:pg/month-bucket}}` 可定位使用该年月表达式的产品。如果引用来自整篇共享稿，还要查看选用该篇的产品。逐项核对签名、输入条件、返回值和例子。厂商依据留在本维护索引和各库的逐项对照表中。[编写与展开规则](../../../docs/ai/conversation.md)

在 `6ff1f8e3bb76` 的宿主基线上，17 种数据库与跨源 Calcite 共包含 921 篇基础专题、11 份版本或兼容级别正文及 18 份年月模板。下表记录整篇复用和日期差异的依据。

| 产品和专题 ID | 核对结果与维护范围 |
| --- | --- |
| MySQL、TiDB `string-length` | 两库均选用共享正文，已知与未知版本均读取同一篇。两方资料支持字符、字节、位长度及别名、`NULL` 传播和 `utf8mb4` 中文示例。MySQL 资料和实库均为 8.0.46，TiDB 资料为 8.5.8，实库记录为 8.5.3。[共享正文](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/string-length.md) · [MySQL 选用](../../../core/core-backend/src/main/resources/ai/prompts/dialects/mysql/topics/string-length.md) · [TiDB 选用](../../../core/core-backend/src/main/resources/ai/prompts/dialects/tidb/topics/string-length.md) · [MySQL 核对记录](mysql-8.0.46.md) · [TiDB 核对记录](tidb-8.5.8.md) |
| MySQL、MariaDB `identifiers` | 两库均选用同一篇分段引用的正文。在各自默认模式及 `ANSI_QUOTES` 下均核对过包含空格、保留字与反引号的物理名称。PG 系产品使用双引号，按自己的原 ID 保留产品正文。[共享稿](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/identifiers.md) · [逐项对照](mysql-query-structure.md) |
| MySQL、TiDB `date` | 两库的年月模板相同，日期正文分别说明零月、零日及时间戳范围。对同一零月样本，MySQL 8.0.46 返回 `2025-00`，TiDB 8.5.3 返回 SQL NULL。[日期对照](mysql-date-topics.md) |
| MariaDB、Apache Doris、MongoDB BI `date` | 初次盘点时三份正文使用相同的年月示例。本次分别补上 MariaDB 的日期输入条件和 MongoDB BI 的关系映射边界；Doris 仍使用自己的日期专题。[MariaDB、MongoDB BI 对照](mysql-date-topics.md) · [Doris](doris-3.x.md) |

同名专题、相同模板或相同 SQL 示例都可以用于发现候选。共享正文还需核对返回含义。例如 [Elasticsearch SQL](es-guide.md) 和 [MongoDB BI](mongo-guide.md) 的 `COUNT(DISTINCT ...)` 示例相同，Elasticsearch 的专题写明其结果为近似基数。

构建后端后，在仓库根目录运行 `uv run python tests/ai-service/run.py --packaged-dialects`。它直接检查 `CoreApplication.jar`，逐份核对方言专题、共享片段和 SQL 模板的内容及副本数。

仅调整相同正文的存放方式时，在 SQL 编辑器和计算字段抽屉分别核对受影响数据库的目录、搜索、按 ID 读取以及已知和未知版本的选择，读回内容一致即可沿用已有实库结果。新增或改变写法时，在对应产品、版本或兼容级别核对 SQL 的手动运行结果及适用公式的生成、绑定、校验、应用和明细。仅适用于原生 SQL 的语法在 SQL 入口运行，计算字段入口核对专题说明及公式限制。验收记录分别写明资料基线、实际数据库版本和已验证入口。[助手方言专题验收](../../../docs/development/validation.md#助手方言专题验收)

数据集 SQL 可以使用数据源的原生查询语法。计算字段草稿另经字段绑定和公式校验，手动预览再交给实际查询引擎。[双编辑器方言回归](../DatasetSqlDialectRegression.java) 验证当前引擎的检索、正文读回和受支持公式的字段绑定。[计算字段预览回归](../CalcFieldPreviewRegression.java) 检查支持与拒绝路径、SQL 编译和预览结果。
