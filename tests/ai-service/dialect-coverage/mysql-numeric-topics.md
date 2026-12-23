# MySQL 组的类型转换、数值运算与空值

2026-12-03 核对。下表每行对应一个产品目录中的稳定 ID。29 篇均保留产品正文。最接近的两个候选是 MySQL 和 TiDB 的 `numeric`：两者对 DECIMAL 半值向远离零方向舍入，MySQL 的浮点舍入依赖平台数学库，TiDB 8.5 的浮点路径显式使用最近偶数。产品资料各自保留这一条件。五库共用条件表达式说明。MySQL 与 TiDB 的数值专题把浮点舍入差异放在共同说明之前。

| 产品 | 专题 ID | 复核后的维护决定与依据 |
| --- | --- | --- |
| MySQL | `numeric` | 修订精确与近似参数的 ROUND 示例及有符号 BIGINT 的 ABS 溢出边界。 |
| MySQL | `predicates` | 补“空值补零”检索。保留 8.0 逐字节位运算、SQL 模式、三值逻辑及候选分支推导。 |
| MySQL | `types-literals` | 保留。CAST 目标含空间类型，YEAR、AT TIME ZONE 等写法有 8.0 小版本门槛。 |
| TiDB | `numeric` | 修订 DECIMAL 与 DOUBLE 两条 ROUND 路径和 ABS 溢出条件，固定版本实现见下。 |
| TiDB | `predicates` | 补“空值补零”检索。保留二进制串的位运算差异、ILIKE 和升序阈值示例。 |
| TiDB | `types-literals` | 保留。v8.5.8 的 VECTOR 转换和自建集群的空间类型限制须单独说明。 |
| MariaDB | `ref-arithmetic-operators` | 补“除法”检索。保留 13.0.2 HELP 的数值除法、取余和四则样本。 |
| MariaDB | `ref-bit-functions` | 补“位运算”检索。HELP 以符号和 BIT_COUNT 组织，StarRocks 则区分两种右移函数。 |
| MariaDB | `ref-comparison-operators` | 补“空值比较”检索，保留行值比较、COALESCE 和 NULL 安全等号。 |
| MariaDB | `ref-control-flow-functions` | 补“空值补零”检索，保留 NVL 和三参 NVL2 的分支。 |
| MariaDB | `ref-data-types` | 补“小数精度”检索，以有确定值和结果类型的示例说明 DECIMAL 与 DOUBLE。保留 MariaDB 的 JSON、UUID 及网络类型。 |
| MariaDB | `ref-language-structure` | 补“字面量”检索，说明 13.0.2 默认、ORACLE 和 EMPTY_STRING_IS_NULL 对空字符串的处理。 |
| MariaDB | `ref-logical-operators` | 补“三值逻辑”检索，修订 `\|\|` 的会话条件和含 NULL 的逻辑或结果。 |
| MariaDB | `ref-numeric-functions` | 补“绝对值”检索，修订 ABS、ROUND 和 CRC32 的签名或边界。CRC32C 仍是独立函数。 |
| MariaDB | `ref-operators` | 补“运算优先级”检索，用纯常量示例说明 AND、OR 的运算顺序。 |
| StarRocks | `ref-bit-functions` | 补“位运算”检索，修正两种右移对负数的补位、返回类型及 NULL 传播。固定版本官方页按正文标题、语法及示例定位。 |
| StarRocks | `ref-condition-functions` | 补“空值补零”检索，保留条件函数清单及分支行为。 |
| StarRocks | `ref-math-functions-1` | 保留。ABS 等函数按 3.5 分册编排，双曲函数、角度和随机数有各自的签名。 |
| StarRocks | `ref-math-functions-2` | 补“金额舍入”检索，保留 DROUND、DSQRT 等产品别名。 |
| StarRocks | `ref-numeric` | 补“小数精度”检索，保留 LARGEINT 等产品整数类型。 |
| StarRocks | `ref-sql-functions` | 补“显式转换”检索，保留 CAST、Lambda 及窗口函数的表达式位置。 |
| StarRocks | `types-and-nulls` | 保留。ARRAY、MAP、STRUCT 与 Bitmap/HLL 状态列的使用条件不同于关系映射。 |
| MongoDB BI | `analytics` | 修订异名专题。“空值补零”、IFNULL 均可定位。说明数值为 NULL、0 和负数的结果，区分 SQL、计算字段和数组映射后的计数。 |
| MongoDB BI | `ref-cast-functions-and-operators` | 补“显式转换”检索，仅覆盖连接器支持清单中的 CAST、CONVERT。 |
| MongoDB BI | `ref-comparison-functions-and-operators` | 补“空值比较”检索。比较、COALESCE 和成员判断作用于关系映射后的列。 |
| MongoDB BI | `ref-control-flow-functions-and-operators` | 补“条件分支”检索。保留 CASE、IF、IFNULL、NULLIF 的连接器清单。 |
| MongoDB BI | `ref-logical-operators` | 补“三值逻辑”检索。保留连接器声明的逻辑操作符及关系字段过滤示例。 |
| MongoDB BI | `ref-numeric-functions-and-operators` | 保留。连接器的有限清单将四则运算与标量数值函数放在同一篇。 |
| MongoDB BI | `types-and-nulls` | 保留。BSON 字段、缺失值和数组取决于 mongosqld 暴露的关系映射及行粒度。 |

## 版本、实测与入口

- MySQL Community 8.0.46、MariaDB 13.0.2 和 TiDB v8.5.3 均在合成只读查询中将 `CAST('12.345' AS DECIMAL(6,2))` 转为 12.35。三者的 `ROUND(2.5)`、`ROUND(25E-1)`、`ROUND(-2.5)`、`ROUND(-25E-1)`、`TRUNCATE(-2.5,0)` 依次得 3、2、−3、−2、−2。协议中定点 CAST 和定点 ROUND 的类型均为 NEWDECIMAL，指数形式的 ROUND 为 DOUBLE。MySQL 手册注明近似数结果受 C 库影响。TiDB v8.5.8 源码中 DECIMAL 调用 ModeHalfUp，浮点数调用 RoundToEven。TiDB 精度手册的指数常量示例写作 3，记录实际实例和固定版本实现有助于分辨该差异。[MySQL 舍入规则](https://dev.mysql.com/doc/refman/8.0/en/precision-math-rounding.html) · [TiDB 精度手册](https://docs.pingcap.com/tidb/stable/precision-math/) · [TiDB 参数分派](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/expression/builtin_math.go#L355) · [TiDB 浮点舍入](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/types/helper.go#L26)
- 上述三库的 `ABS(-7)`、`9/NULLIF(0,0)`、`IFNULL(0,9)`、`IFNULL(NULL,9)`、`NULL <=> NULL`、`2 NOT IN (1,NULL)` 依次得 7、NULL、0、9、1、NULL。`CAST('bad' AS SIGNED)` 在这些 SELECT 中返回 0 并产生告警 1292。对有符号 BIGINT 最小值求 ABS，三库均报 1690（SQLSTATE 22003）。`IFNULL(0,9)` 与 `NULLIF(0,0)` 的结果类型在 MySQL、TiDB 为 LONGLONG，MariaDB 为 LONG。[MySQL 8.0.46 对照](mysql-8.0.46.md) · [TiDB 8.5.8 对照](tidb-8.5.8.md) · [MariaDB 13.0.2 对照](mariadb-13.0.2.md)
- MariaDB 13.0.2 的整串 CRC32 与用前段结果续算均为 4227209140，CRC32(NULL) 得 NULL，CRC32C('MariaDB') 得 809606978。默认模式中 `1 OR 0 AND 0` 得 1，`(1 OR 0) AND 0` 得 0。在启用 PIPES_AS_CONCAT 的会话中 `'a' || 'b'` 得 ab。默认会话或只设 ORACLE 时 `'' IS NULL` 均得 0，只设 EMPTY_STRING_IS_NULL 时得 1。[CRC32 签名与版本](https://mariadb.com/docs/server/reference/sql-functions/numeric-functions/crc32) · [MariaDB SQL_MODE](https://mariadb.com/docs/server/server-management/variables-and-modes/sql_mode)
- StarRocks 3.5 固定英文快照的两个右移文件名交叉，按函数标题与签名定位。INT 的 −2 算术右移一位得 −1，逻辑右移一位得 2147483647。两个结果仍为 INT，任一参数为 NULL 时都返回 NULL。此前 StarRocks 3.5.21 的正式 Provider 已核过 ABS 逐笔结果 10、20、5、7。[算术右移的固定源页](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/bit-functions/bit_shift_right_logical.md) · [逻辑右移的固定源页](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/bit-functions/bit_shift_right.md) · [3.5 对照和实测](starrocks-3.5.md)
- MongoDB Connector for BI 的支持清单基线为 2.2，已测实例为 mongosqld 2.14.28，协议版本为 5.7.12。DataEase 正式 SQL 预览执行 `IFNULL(NULL,0)`、`IFNULL(0,7)` 和 `IFNULL(-7,0)` 得 0、0、−7。原有真实模型提议的 `ABS([合成金额])` 绑定到字段后通过明细校验，输入 −7 得 7。组内其他产品的空值比较结论不移植到 BSON 文档层。[连接器支持清单](https://www.mongodb.com/docs/bi-connector/current/supported-operations/) · [连接器资料与验证](mongo-guide.md)
- 两个正式助手的受控检索覆盖以上 29 篇，分别在可识别版本及未知版本中以业务词或函数名检索并按 ID 读取完整正文。数据集 SQL 使用产品的原生调用，计算字段助手要求使用当前可绑定字段及支持的函数，例如数值 `COALESCE([金额], 0)`；IFNULL、BIT_SHIFT_RIGHT 和 CRC32 等 SQL 拼写超出当前助手公式清单。五个单源场景中，受控抽屉提案均将 COALESCE 的显示字段绑定为字段 ID，并对 IFNULL 返回 unsupported_formula_function。该提案回归使用受控预览，数据库值与历史真实模型记录单列于上。
