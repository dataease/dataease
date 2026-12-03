# PostgreSQL、GaussDB 与 KingbaseES 的文本、匹配和全文检索

按“字符串截取”“字节长度”“正则提取”“相似搜索”“相关度排序”等业务词检索，再读当前产品命中的 ID。27 个产品与专题组合均保留各自的正文。相同的字符截取或全文匹配示例只覆盖了各页的一部分；各页均无模板依赖。KingbaseES、GaussDB 直连即使已知实例模式也优先采用 PostgreSQL 语法。一种写法失败，先找等价 PostgreSQL 写法，仍不能满足问题时，才使用实际版本与模式已确认的专用语法。

## PostgreSQL

17.12 目录给出函数、运算符的重载和返回类型，手册说明匹配范围、排序规则、版本以及扩展条件。确定性排序规则的限制按 17 系列手册记录。扩展按目标数据库是否启用和扩展模式是否可见判断；未知服务器版本仍可检索这些专题，使用前须核对其条件。[17.12 逐项索引](pg-17.12.tsv) · [字符串函数](https://www.postgresql.org/docs/17/functions-string.html) · [模式匹配](https://www.postgresql.org/docs/17/functions-matching.html) · [全文检索函数与运算符](https://www.postgresql.org/docs/17/functions-textsearch.html)

| ID | 处理与依据 |
| --- | --- |
| `ext-citext` | 修订“忽略大小写比较”检索。citext 1.6 的比较和正则重载受类型、数据库区域和搜索路径影响。 |
| `ext-fuzzystrmatch` | 保留。fuzzystrmatch 1.2 包含编辑距离及多种读音编码，距离是插入、删除、替换的成本。 |
| `ext-pg-trgm` | 修订“相似搜索”检索。pg_trgm 1.6 提供整串、局部词与严格词边界相似度，各有独立阈值和距离运算符。 |
| `ext-unaccent` | 保留。unaccent 1.1 按指定或默认词典去除重音，规则影响输出。 |
| `operators-string` | 修订。前缀、正则、排序和连接符按操作数类型区分；表达式可以采用自己的排序规则。 |
| `operators-textsearch` | 修订检索。tsquery 的相邻词、组合和包含运算与 tsvector 匹配分开，GaussDB 操作符页没有同一组重载。 |
| `ref-matching` | 修订。LIKE 的字面下划线、整串匹配与 POSIX 子串匹配分开。17 的三种匹配均要求确定性排序规则。 |
| `ref-string-1` | 修订。区分字符数、编码字节、NULL 和排序规则；还包含 Unicode 规范化和标识符解析。 |
| `ref-string-2` | 修订。REGEXP_MATCH 无匹配返回标量 NULL，REGEXP_MATCHES 无匹配为零行；计数、位置等四个正则函数有 15 起的版本界限。 |
| `ref-string-3` | 修订。字符截取、查找与拆分可按业务词检索。区分 SQL 和字段公式的 SUBSTRING 写法；TO_BIN、TO_OCT 从 17 起可用。 |
| `ref-string-4` | 修订。UNICODE_ASSIGNED 要求版本 17 起及 UTF8；同页覆盖 UNISTR、UPPER 和文本运算符。 |
| `ref-textsearch-1` | 修订。显式匹配查询与文档的分词配置，区分没有命中与 NULL 文档；覆盖 JSON 文档分词、权重和查询构造器。 |
| `ref-textsearch-2` | 修订“相关度排序”检索。除了 TS_RANK，还有权重过滤、摘要、词典诊断及查询改写；GaussDB 的诊断另成一篇。 |
| `ref-textsearch-3` | 保留。网页搜索语法、集合式词元展开及全文谓词同页，须区分返回的查询、行集与布尔值。 |

17.12 的只读样本中，REGEXP_MATCHES 对 a1a2 全局匹配 a[0-9] 返回两行，无匹配返回零行；REGEXP_MATCH 无匹配返回 NULL。TO_BIN(8) 得 1000，TO_OCT(8) 得 10，UNICODE_ASSIGNED('月') 为真。本轮测试数据库可用但未启用上述四个扩展。已有 17.12 隔离库启用扩展时，大小写比较 Order/order 为真，zone/zones 的编辑距离为 1，order 与自身相似度为 1，默认词典将 Été 转为 Ete。[15 的正则函数](https://www.postgresql.org/docs/15/release-15.html) · [17 的文本函数](https://www.postgresql.org/docs/17/release-17.html) · [各扩展手册与验证基线](pg-17.12.md)

## GaussDB

资料基线为华为云商业 GaussDB 集中式 V2.0-8.x。以下签名与兼容选项按该手册记录；实库值来自 openGauss 5.0.0 A 模式，商业实例须另行补验。[逐项索引](gaussdb.tsv) · [字符处理函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html) · [模式匹配](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0361.html)

| ID | 处理与依据 |
| --- | --- |
| `char-ops` | 保留。定长 bpchar 的 LIKE 扩展重载涉及 SQL_COMPATIBILITY 和特定比较选项。 |
| `encoding` | 保留。CONVERT_TO_NOCASE 生成目标编码的 bytea；UTF-8 下字符计数不能代替编码后的字节数。 |
| `mask` | 保留。各类邮箱、数字、银行卡掩码依赖产品函数及各自参数。 |
| `pattern` | 修订。优先用 LIKE、ESCAPE 与 POSIX 谓词；REGEXP、RLIKE 有 B 兼容限制。 |
| `search-debug` | 保留。解析器和词典提供诊断行，PG 同用途函数分别位于不同的综合页。 |
| `search-ops` | 保留。厂商列出匹配、布尔组合、包含等运算；PG 操作符页还列相邻词和顺序比较。 |
| `string-1` | 保留。字符计数与字节计数已有 UTF-8 样本；同页包含 LENGTHB、INSTRB 和兼容设置影响的 LPAD 等。 |
| `string-2` | 修订。REGEXP_MATCHES 全局取匹配行，A 模式把空标志串当作 NULL。商业手册将单数 REGEXP_MATCH 也标记为 setof text[]，具体返回形状留商用实例核对。 |
| `string-3` | 修订。SUBSTRING 对文本按字符计数，STRPOS 返回字符位置。SUBSTRB、SUBSTRING_INDEX 另有产品签名与条件。 |
| `text-properties` | 修订“排序规则”检索。TEXTLEN 返回文本逻辑长度，PG_COLLATION_FOR 返回表达式字符序名。 |
| `text-search` | 修订“相关度排序”检索。包含产品的 TO_TSVECTOR_FOR_BATCH、相关度与摘要函数，配置须与查询配对。 |

openGauss 5.0.0 A 模式样本中，转义 LIKE、POSIX 子串与 SIMILAR TO 整串匹配均符合预期。用 simple 配置检索 red pen，查询 pen red 命中，查询 blue 未命中，文档为 NULL 时向量为 NULL。REGEXP_MATCHES 在相同样本得到两行和零行。[检索配置与函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2029.html) · [GaussDB 资料与实库边界](gaussdb.md)

## KingbaseES

资料对应 V8 SQL 参考手册，实库为 V009R001C010 的 PG 与 SQL Server 两种模式。综合页按手册顺序还包含日期、窗口和系统函数，两个产品各自的单项文本专题均无法替代整篇。[逐项索引](kingbase.tsv) · [V8 函数手册](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html)

| ID | 处理与依据 |
| --- | --- |
| `ref-builtins-4` | 修订。OCTET_LENGTH 对文本按编码字节计数，与按字符的 CHAR_LENGTH 对照；同页还含 POSITION、NLSSORT 和各种正则重载。 |
| `ref-builtins-5` | 修订。STRPOS 的结果是整数位置；SUBSTRING 按字符截取，REGEXP_MATCHES 可产生多行，同时保留该产品的 SUBSTRB、SCORE 等条目。 |

两个模式对 UTF-8 文本“沪A”的字符数和字节数分别为 2、4。截取第 2 个字符均得到 A。STRPOS 在“沪A沪”中找 A 得 2，找 X 得 0；两个模式分别显示返回类型为 integer 和 int。LIKE 转义字面下划线、NULL 匹配、正则集合的行数、显式 simple 的全文检索也在两种模式核对过。V8 及其他模式的专用签名仍按产品资料限定。[V8 STRPOS](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#strpos) · [两种实库模式的版本](kingbase-guide.md)

两种助手的受控工具均在已知和未知版本中按业务词检索并读回本表全部专题。对三个产品调用计算字段建议工具，SUBSTRING([工单代码], 1, 2) 均绑定到文本字段，受控预览通过；REGEXP_MATCHES 均被公式函数清单拒绝。集合式正则的多行结果在数据集 SQL 核对。
