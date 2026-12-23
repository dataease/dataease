# MySQL 组的 JSON 路径与集合取值

以单源数据集为范围。选择专题时先确定输入是 JSON、SQL 复杂类型、MariaDB 动态列 BLOB，还是 mongosqld 已映射的关系列。以下 18 个产品专题保留各自入口。MySQL 与 TiDB 可分别选用 JSON 构造、提取和校验的共同说明。最接近的两对是 MySQL 和 TiDB 的构造与路径专题。构造共享部分为 JSON_ARRAY、JSON_OBJECT 和修改函数，两篇还分别涉及 Schema 报告、存储或 TiDB 注册别名。路径专题的 JSON_VALUE、JSON_TABLE 和存储行为也不同。其余候选的类型、函数集或所需对象差异更大。

| 产品 | 现有 ID | 结论与核对依据 |
| --- | --- | --- |
| MySQL 8.0.46 | `json-documents` | 修订。JSON_OBJECT 拒绝 SQL NULL 键但接受空字符串键，JSON_ARRAY(NULL) 保存 JSON null。本篇还覆盖验证报告及二进制存储。 |
| MySQL 8.0.46 | `json-search` | 修订。文档缺键和 SQL NULL 输入都可产生 SQL NULL，显式 JSON null 的 JSON_TYPE 为文本 'NULL'。保留 8.0.21+ JSON_VALUE 和 JSON_TABLE 返回类型与行粒度。 |
| MariaDB 13.0.2 | `analytics` | 修订。JSON_VALUE 的两参数签名取标量，数组、缺键及 JSON null 均可得 SQL NULL，需结合路径存在性。 |
| MariaDB 13.0.2 | `ref-dynamic-column-functions` | 修订。动态列 BLOB 要用带 AS 类型的 COLUMN_GET，COLUMN_CREATE 的 SQL NULL 不产生键，COLUMN_EXISTS 返回 0。 |
| MariaDB 13.0.2 | `ref-json-functions` | 修订。补 JSON_EXISTS 签名与缺键行为，替换没有调用 JSON_OBJECTAGG、JSON_SCHEMA_VALID 的示例。JSON 是 LONGTEXT 别名，此索引另含 JSON_QUERY、JSON_NORMALIZE 等条目。 |
| TiDB 8.5.8 | `json-build` | 保留。构造对象和数组、补丁删除、变换次序及 JSON_APPEND 旧名的登记状态均有对应案例。 |
| TiDB 8.5.8 | `json-search` | 修订。保留 JSON_STORAGE_FREE 的 TiDB 行为与 JSON_TABLE、JSON_VALUE 的版本限制，补缺键检索和计算字段引用 SQL 投影。 |
| StarRocks 3.5 | `ref-array-functions-1` | 修订读取条件。数组交集仍返回 ARRAY，ARRAY_POSITION 返回位置，不能套用 JSON 路径函数。 |
| StarRocks 3.5 | `ref-array-functions-2` | 修订。ELEMENT_AT 的 SQL ARRAY 首项下标为 1。UNNEST 是行源。 |
| StarRocks 3.5 | `ref-bitmap-functions-1` | 修订。BITMAP_CONTAINS 和 BITMAP_HAS_ANY 的返回类型拼写改为 BOOLEAN。重复整数只产生一个成员。 |
| StarRocks 3.5 | `ref-bitmap-functions-2` | 修订。TO_BITMAP 构造整数位图，UNNEST_BITMAP 在 SQL 中输出成员行，顺序由 ORDER BY 确定。 |
| StarRocks 3.5 | `ref-dict-functions` | 修订。DICT_MAPPING 依赖主键字典表并返回值列类型，DICTIONARY_GET 依赖字典对象并返回 STRUCT。缺键策略和对象不存在是两种条件。 |
| StarRocks 3.5 | `ref-json-constructor-functions` | 修订。JSON_ARRAY 的多个实参按序加入同一 JSON 数组，SQL NULL 成为其中的 JSON null。 |
| StarRocks 3.5 | `ref-json-functions` | 修订。箭头返回 JSON，判断缺键需要保留路径存在标记。 |
| StarRocks 3.5 | `ref-json-query-and-processing-functions` | 修订。JSON_EXISTS 区分显式 null 和缺键，JSON_QUERY 返回 JSON，GET_JSON_STRING 取 SQL 字符串，JSON_EACH 生成多行。 |
| StarRocks 3.5 | `ref-map-functions` | 修订。ELEMENT_AT 按键取有类型的值，缺键和值为 SQL NULL 时都可能得到 SQL NULL。MAP_KEYS 可用于判断键存在。 |
| StarRocks 3.5 | `ref-semi-structured` | 修订读取条件。保留 ARRAY、JSON、MAP、STRUCT 的不同下标与字段访问方式。 |
| StarRocks 3.5 | `ref-struct-functions` | 修订。NAMED_STRUCT 的字段按定义用点号读取，ROW 创建的字段名由引擎生成。 |

MongoDB Connector for BI 的补充入口为 `types-and-nulls`。表、列、类型及数组展开由关系 schema 决定，SQL NULL 本身不足以还原 BSON 来源。本机 mongosqld 2.14.28 明确拒绝 JSON_EXTRACT。其 5.7.12 兼容版本号不能充当 MySQL 原生能力清单。[MongoDB 关系映射](https://www.mongodb.com/docs/bi-connector/current/schema-configuration/) · [连接器支持表](mongo-guide.md)

## 样本与复核

- MySQL 8.0.46、MariaDB 13.0.2、TiDB 8.5.3 用 `JSON_OBJECT('qty',2,'tags',JSON_ARRAY('A',NULL))` 构造文档。三库首元素解引号后均为 A，qty 类型为 INTEGER，第二项类型等于文本 'NULL'，对该项执行 IS NULL 得 0。缺键的存在标记为 0，对其提取值和 SQL NULL 输入的提取值执行 IS NULL 均为 1。MySQL 空字符串键成功取回 2。MariaDB 动态列取回无符号整数 2，空值列和缺列的 COLUMN_EXISTS 都为 0。
- StarRocks 3.5.21 用显式 null、缺键和 SQL NULL 文档分别查询同一路径。JSON_EXISTS 依次返回 1、0、SQL NULL，JSON_QUERY 结果上的 IS NULL 均为真。用 JSON_STRING 序列化后，只有第一行得到四字符文本 `null`。SQL ARRAY 下标 1 返回 10，0 和越界下标返回 SQL NULL。Map 的空值键和缺键均取出 SQL NULL，MAP_KEYS 保留空值键。具名结构体读出 2，位图 `2,2,7` 展开为 2 和 7。字典对象不存在已测，已有字典表和对象的取值条件依据 3.5 固定版手册。
- mongosqld 2.14.28 经 DataEase 单源 SQL 预览，合成的两个关系列返回 A/2 与 B/NULL，IS NULL 分别为 0、1。这个样本核对 SQL 投影；实际 BSON 字段缺失与显式 null 的映射取决于部署的 schema。
- 两个助手按业务词与函数名检索，再读取产品正文。计算字段提议拒绝 MySQL/TiDB/MongoDB BI 的 JSON_EXTRACT、MariaDB 的 JSON_VALUE、StarRocks 的 JSON_QUERY。原生 SQL 可先生成有名称的标量列，再在计算字段引用该列。计算字段工具的受控字段绑定与直接数据库查询分别验证。

按表中专题 ID 定位固定版本和章节。MySQL 8.0 的检索和构造条目、MariaDB 13.0.2 的函数索引、TiDB 8.5.8 的注册与不支持项、StarRocks 3.5 的每个函数及类型均有独立来源。[MySQL 手册索引](mysql-8.0.46.md) · [MariaDB 函数索引](mariadb.tsv) · [MariaDB 动态列](https://mariadb.com/docs/server/reference/sql-structure/nosql/dynamic-columns) · [TiDB 8.5.8 条目](tidb-8.5.8.tsv) · [StarRocks 3.5 条目与固定版本章节](starrocks.tsv)
