# PG 组三种产品的数值、转换与空值

同一业务问题可以命中不同 ID。选择共享正文时，逐篇比较了输入与返回类型、NULL、数值与版本示例、兼容模式和模板依赖。下面 30 篇均独立维护，均不引用月份模板。两条表达式采用相同写法，仍需保留它们所在页的其他重载和限制。

## PostgreSQL

资料基线为 PostgreSQL 17.12。函数目录及运算符目录提供实际重载，手册提供解析、结果和错误边界。已知和未知版本均可查到这些 ID，正文中有版本条件的重载须以实际版本为准。[逐项索引](pg-17.12.tsv) · [类型转换](https://www.postgresql.org/docs/17/typeconv.html) · [数学函数与操作符](https://www.postgresql.org/docs/17/functions-math.html)

| ID | 结论及与其他产品的区别 |
| --- | --- |
| `expressions` | 修订。金额文本先对空串做 NULLIF 再 CAST。页内还有 PG 美元引用、具名参数、数组切片与限定运算符。 |
| `operators-math-1` | 保留。整数除法向零截断，页内按左右类型列出重载；GaussDB 集中式手册的 4/3 保留小数。 |
| `operators-math-2` | 保留。包含异宽整数比较、浮点开方及按运算类型返回的位操作。与上页按操作符分工。 |
| `ref-cast-1` | 保留。bit 至 macaddr8 的目录重载包含范围、多范围及网络地址。 |
| `ref-cast-2` | 保留。money 至 xid 包含对象标识符、时间类型、范围边界。GaussDB 三篇按产品转换函数划分。 |
| `ref-comparison` | 修订。混合字段行值的 IS NULL 与 IS NOT NULL 均为假，同时保留 PG 空值计数及 DISTINCT 比较。 |
| `ref-conditional` | 修订。NULLIF(1,2.2) 返回 numeric，空串与 SQL NULL 分开，GREATEST/LEAST 忽略混合 NULL。 |
| `ref-formatting` | 修订数字格式检索。模板用于展示或解析，ISO 年周与日历年有别；GaussDB 的 TO_DATE 重载和返回类型不同。 |
| `ref-logical` | 保留。仅讲三值逻辑，GaussDB 的异名候选 expressions 还包含类型解析、字符序、行比较和时间间隔。 |
| `ref-math-1` | 修订。ABS 的 NULL、整数最小值溢出与数值字段绑定。GaussDB 的同名 ABS 位于另一套综合函数索引中。 |
| `ref-math-2` | 修订。带上下界的 random 从 17 开始提供；区分 numeric 与浮点的半值舍入。 |
| `ref-math-3` | 保留。WIDTH_BUCKET 同时支持等宽桶和边界数组，返回 integer；GaussDB 文档只列两个四参重载。 |
| `types` | 修订小数精度检索。保留 PG 序列简写、范围、复合类型与时间类型等内容。 |

17.12 只读样本中，空串 IS NULL 得假，空串先归一再转 numeric 得 NULL，'12.345' 转 numeric(6,2) 得 12.35。整数 3/2 得 1；显式提升为 numeric 后比率为 1.5。NULLIF(1,2.2) 返回 numeric 1。GREATEST/LEAST 对 3、NULL、7 分别返回 7、3。numeric 2.5 舍入为 3，本实例的 double precision 2.5 舍入为 2。闭区间 random(4,4) 返回 integer 4。[条件表达式](https://www.postgresql.org/docs/17/functions-conditional.html) · [比较谓词](https://www.postgresql.org/docs/17/functions-comparison.html) · [PostgreSQL 17 新增随机重载](https://www.postgresql.org/docs/17/release-17.html)

## GaussDB

资料基线为华为云 GaussDB 集中式 V2.0-8.x。商用实例的各项结果由 1023250 补验；下方另列本次 openGauss 的观测。DE 直连按 PostgreSQL 写法起草，只有 PostgreSQL 写法及其等价式不能满足要求时，才按已确认的模式尝试专有语法。[逐项索引](gaussdb.tsv) · [条件表达式函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2050.html)

| ID | 结论及与其他产品的区别 |
| --- | --- |
| `arithmetic` | 修订。4/3 的手册值约为 1.33333333333333，`^` 求幂。具体与参数类型、模式有关。 |
| `cast-1` | 保留。从 abstime_text 至 timestamptz_to_smalldatetime，包含产品的旧时间类型和 smalldatetime 转换。 |
| `cast-2` | 保留。TO_BINARY_FLOAT、TO_DATE 等有格式、模式或转换失败的不同重载。 |
| `cast-3` | 保留。含 TO_NUMBER 默认返回值和时间戳等重载；TO_NCHAR 跨页承接上篇。 |
| `catalog` | 保留。PG_TYPEOF 返回 regtype，COLLATION FOR 单独返回字符序。PG 的同用途内容分散在系统信息页。 |
| `conditional` | 修订。GREATEST/LEAST 在 A 10c/s1 下遇任一 NULL 返回 NULL，LNNVL 要求 10c/s2，IFNULL 仅限 B 模式。 |
| `expressions` | 保留。三值逻辑同时涉及 UNION 公共类型、行与数组、字符序及时间间隔。 |
| `hash` | 保留。哈希数值并非业务唯一键；本页涵盖华为列出的数组、范围、numeric 和文本函数。 |
| `numeric-1` | 修订。ABS 的返回类型随输入，公式应绑定数值字段；另有 tinyint、文本与数值比较、NaN 处理等专有条目。 |
| `numeric-2` | 修订。WIDTH_BUCKET 接受数值或 double precision 的上下界与桶数，返回 int。无需借用 PG 的边界数组签名。 |
| `types-scalar` | 修订小数精度检索。覆盖 B 5.7/s1 的数字别名、无符号整型、二进制及日期类型。 |

openGauss 5.0.0 A 模式中，空 varchar 是 NULL。COALESCE 对 NULL、0、−4 分别得 7、0、−4。混入 NULL 的 GREATEST/LEAST 返回 7、3。4/3 转 numeric(5,2) 得 1.33；17 在 [0,40) 的四个等宽桶中属于第 2 桶，结果为 integer。商业 GaussDB 的 10c/s1 条件与本实例分开记录。[数字操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2013.html) · [数字操作函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2014.html) · [类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2020.html)

## KingbaseES

资料基线为 KingbaseES V8 SQL 参考手册。两个同版本 V009R001C010 连接分别处于 PG 和 SQL Server 模式。已知模式也优先用 PG 等价表达式。V8 Oracle/MySQL 模式的条目按原厂资料限定，缺同模式同版本实测。[逐项索引](kingbase.tsv) · [V8 基本元素](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/datatype.html) · [V8 函数](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html)

| ID | 结论及与其他产品的区别 |
| --- | --- |
| `grammar-conditions` | 修订。含 NULL 的 NOT IN 可产生未知值；保留 Kingbase 的 JSON 判断、浮点条件及组合语法。 |
| `grammar-expressions` | 保留。CASE 与通用章节交集有限，同页含 MySQL 模式的 INTERVAL、宿主占位符和构造表达式。 |
| `grammar-operators` | 修订。整数比率明确 numeric 与零分母；同页还有 LIKE、比较及复合操作符。 |
| `grammar-types-1` | 修订。用手册总表、浮点和序数小节纠正 DOUBLE PRECISION 与 BIGSERIAL 的混淆；BINARY_DOUBLE 为 64 位，FIXED 仅限 MySQL 模式。 |
| `ref-builtins-7` | 修订。区分 TRUNC 的日期、数值、文本重载。混合页还覆盖时间格式、文本转换、UNNEST 与聚合，保留原索引归属。 |
| `types-and-nulls` | 修订。金额文本、空串、NULL、零分母及两参数 ISNULL/NVL 的模式界限。此页和 PG 的 types、ref-conditional 均有交集，但覆盖范围及可执行签名不同。 |

两个 V9 模式的空 varchar IS NULL 都是假。主推的 COALESCE、CAST、NULLIF 在两个模式均算出 7/0/−4（空值补 7、保留零和负数）、12.35（金额舍入）、1.5 和 NULL（正常及零分母）。TRUNC 的 numeric 两参样本在两者均为 −12.3，PG 模式查得类型为 numeric。二参 ISNULL(int,int) 在 SQL Server 模式返回 7，在 PG 模式缺少签名。NVL(int,int) 在两种模式都缺少签名。[V8 TRUNC 的三个重载](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#trunc) · [两个模式的既有实际编辑器结果](kingbase-guide.md)

## 助手与计算字段

两种正式场景的受控验收覆盖三个产品、已知及未知版本。每个 ID 均用业务词、函数名或别名检索后读回全文，跨源场景返回 Calcite。数值字段的 ABS、COALESCE 均通过绑定与受控校验；NVL 作为公式在三种来源均被编辑器拒绝。已在 KingbaseES 的两个模式和 openGauss A 的合成画布核对过绑定后的 ABS 对 −10、25 返回 10、25。SQL 原生函数的收录不构成公式支持声明。[KingbaseES 实测](kingbase-guide.md) · [GaussDB 产品和 openGauss 验证范围](gaussdb.md)
