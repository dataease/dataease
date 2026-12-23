# DataEase Calcite 1.35.40-de 跨源只读方言对照

核对日期 2026-12-01。根据当前包和宿主配置，逐条关联注册实现、词法、JDBC 转义，以及上游参考的公开语法、类型和函数形式。运行时专题位于主程序
资源的 calcite/topics；此表用于维护时反向检查。

跨源方言文档随 DataEase 一同发布。升级宿主的 Calcite 构件时，用新 JAR 复验下面的注册项和 SQL 样本，并同步更新运行时专题、资料基线和源码链接。一个部署中的所有跨源会话共用这份参考。

- 宿主使用 DataEase 维护的 `calcite-core-1.35.40-de.jar`。根 POM 指定版本 `1.35.40`，数据源 SDK 声明 `classifier=de`。核对源码为 DataEase 分支 `v1.35.40` 的提交 `2a25de9c67`。[定制源码](https://github.com/dataease/calcite-de/tree/2a25de9c679808164b9edc20726eebafc4ffd3c6) · [根 POM](../../../pom.xml) · [数据源 SDK POM](../../../sdk/extensions/extensions-datasource/pom.xml)
- 跨源回放采用宿主连接的 `lex=JAVA`、`fun=all`、`caseSensitive=false`、`SqlParserImpl#FACTORY` 和 `defaultNullCollation=LAST`。2026-12-02 按相同属性回放合成订单，用 `FLOOR(ts TO MONTH)` 按年月分开汇总，得到 2024-01 为 10、2025-01 为 25、2025-11 为 7。[宿主连接实现](../../../core/core-backend/src/main/java/io/dataease/datasource/provider/CalciteProvider.java)
- 以 calcite-1.35.0 标签的 reference.md 为上游基线。reference 的行号标识精确到各函数形式、符号、类型、
  类型转换矩阵源行、BNF 产生式、空间/未实现条目。Keywords 单独对照宿主解析器；隐式转换矩阵每个源行覆盖全体目标列。纯样例中的结果行不重
  复计为新函数。
[DataEase 固定提交的手册](https://github.com/dataease/calcite-de/blob/2a25de9c679808164b9edc20726eebafc4ffd3c6/site/_docs/reference.md) 与 [Apache 1.35.0 手册](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md) 在此版本内容相同，Git blob 均为 `12f6467fc1daf55d1c7c0611121d857615b22513`。下表可以沿用手册行号；宿主定制的生成和下推行为另查源码与实际运行结果，见[单源方言实现与版本对照](calcite-de-single-source.md)。
- runtime 通过 CalciteConnection.config().fun(SqlOperatorTable.class,
  SqlStdOperatorTable.instance()).getOperatorList() 枚举，按实例对应
  SqlStdOperatorTable / SqlLibraryOperators 的公开静态字段。字段名区分注册名完全相同的不同库实现；
  表中保留库标记和各条 getAllowedSignatures()，这些诊断字符串不能直接用作 SQL。
- jdbc 对照 SqlJdbcFunctionCall 的转义查找表；keyword 对照 SqlParser.getMetadata() 的
  isKeyword / isReservedWord 与上游关键字表。reserved 表示保留字，keyword 表示其余关键字，absent
  表示宿主未将它登记为该词类。

## 运行时专题的手册出处

`execution-scope` 对应上面的固定版本手册与宿主连接实现。其余专题按章节定位，单个调用形式的原文行号见下方行索引的 `reference` 记录。

| 专题 ID | Apache Calcite 1.35.0 手册章节 |
| --- | --- |
| `functions-*`、`predicate-operators` | [运算符与函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions) |
| `from-joins`、`grouping-and-sets`、`pagination`、`pivot-and-pattern` | [查询语法](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#grammar) |
| `pivot-and-pattern` 的行模式 | [MATCH_RECOGNIZE](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#match_recognize) |
| `jdbc-*` | [JDBC 转义函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape) |
| `identifiers` | [标识符](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#identifiers) |
| `types-and-literals` | [数据类型](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#data-types) |
| `type-coercion` | [类型转换](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#type-conversion) |
| `collection-operators` | [集合和构造器](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#value-constructors) |
| `date` | [日期时间函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#datetime-functions) |
| `window-patterns` | [窗口函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#window-functions) |
| `sql-json` | [JSON 函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#json-functions) |

`grouping-and-sets` 中的聚合函数同时参照运算符与函数章节。手册将窗口内的 `COUNT(DISTINCT …)` 列为未实现，DataEase 打包版本的成功样本见 `reference/L1982`。

## 来源与数量

| 来源 | 行数 | 含义 |
| --- | ---: | --- |
| runtime | 516 | 实际注册实例 |
| reference | 866 | 固定手册的表项、语法及条件 |
| jdbc | 69 | 可查找的转义名 |
| keyword | 710 | 宿主和上游关键字并集 |

## 分类口径

| 状态 | 含义 |
| --- | --- |
| executed | 宿主样本成功，校验树选中此注册项 |
| validated | 样本通过校验；当前执行计划未返回结果 |
| registered | 宿主表有此具体实现；样本未单独命中此重载 |
| syntax | 只读 SQL 的子句、字面量、运算符或具有特定上下文的语法 |
| manual | 手册所列调用形式；对应正文注明类型、前提及已验证样本 |
| parser | 默认解析器或一致性级别不接受此写法 |
| context | 依赖指定表、度量、模式或组件，或当前常量计划不能执行 |
| internal | 执行器或规划器内部表达式，无公开的独立调用形式 |
| spatial | 需空间扩展，宿主未注册 |
| unimplemented | 上游本版本列为未实现，宿主无相应成功样本 |
| out | 非编辑器只读查询语句、序列状态操作或 DDL |
| keyword | 词法关键字，用标识符规则处理 |
| jdbc | 宿主实际执行了此 JDBC 转义名的样本 |
| alias | 登记名或语法别名；按所列公开形式使用 |
| variant | 上游同名兼容库的形式，是否能执行取决于实际选中重载 |

## 可复验的样本

用同包 JDBC 的 Statement.executeQuery 运行单行常量、VALUES 或 CTE。校验使用同一连接的
createPrepareContext 和 CalcitePrepare.parse；从校验后的 SqlCall 读取实际选中的注册对象，
避免把同名项都算作已执行。

- 合并重复 SQL 后共 677 个只读样本，其中 556 个读取到结果；另有 65 个通过类型校验但未能按本地计划求值。其余是拒绝路径或特定输入不适用。
  校验树实际命中 340 个注册字段，与公开名、手册形式逐项计数的口径不同。
- 69 个 JDBC 转义名各有样本，实测成功 66 个。CONVERT_TIMEZONE、TO_DATE、TO_TIMESTAMP 已校验返回类型，
  在本地执行计划中未返回结果。
- 在窗口分页专题执行 VALUES(4),(1),(2),(3) 按值编号、跳过两行再取两行，结果为 (3,3)、(4,4)。PIVOT、UNPIVOT、
  QUALIFY、LATERAL、JSON_VALUE、INTERVAL 数值写法、三个窗口表函数均有成功样本。
- 默认解析器拒绝 ::、<=>、!=、%、逗号 LIMIT、MINUS 和 WITH RECURSIVE；MATCH_RECOGNIZE
  的部分写法通过类型校验，本地模式执行失败。上游有函数重载、专用解析器与空间库时，逐项保留先决条件。直连引擎的专有调用与真实适配器下推都需对应环境验证。

每个样本的 SQL、校验类型、JDBC 类型和返回值或错误类别见
[可重放样本表](calcite-1.35.40-de-samples.tsv)。使用同包、同连接属性重放 sql 列。
每个结果最多显示前十行，以斜线分行、逗号分列；会话身份、当前时间和随机值仅记录变化原因。
文本字段的换行、制表和反斜线用转义保存。validated 表示可确定查询类型，rejected 表示未得到类型。

## 行索引

见同目录的 [calcite-1.35.40-de.tsv](calcite-1.35.40-de.tsv)。source 和 id 的组合唯一。topic
为横线的记录附有范围外理由；其余记录的 topic 对应实际可检索的 Markdown 专题。
