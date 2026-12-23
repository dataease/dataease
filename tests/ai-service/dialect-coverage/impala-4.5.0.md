# Apache Impala 4.5.0 查询和内置函数对照

DataEase 单源直连类型 `impala`。跨源模式使用 Calcite。检索日期为 2026-12-01。版本基线是 Apache Impala 源码标签 `4.5.0`，所用归档的 SHA-256 为 `68e426f21fa102777e431eedbd9084710ef557703bd129e555df69df1bc746d7`。[Apache Impala 4.5.0](https://github.com/apache/impala/tree/4.5.0)

[逐项对照](impala-4.5.0.tsv) 中每行沿用上述版本和检索日期。`source_at_4.5.0` 是官方源树相对路径，XML 路径的片段可按元素 `id` 定位。`topic` 对应两位助手共同使用的专题 ID，`outside` 行在第四列说明原因。函数签名列保留实参类型和 SQL 返回类型。类别可重复引用一项能力，例如函数目录给出 SQL 写法，注册表分别列出其可用重载。[语言参考目录](https://github.com/apache/impala/blob/4.5.0/docs/impala.ditamap)

| 原始材料 | 逐项核对的对象 |
| --- | --- |
| 标量函数注册表 | 287 个公开名称（含别名）、734 个名称与具体重载的组合。内部登记的同名重载单列边界。 |
| 聚合和分析注册表 | 55 个可直接使用的登记名。展开按类型注册的重载，补入可选 NDV 精度、GROUPING_ID 指定分组键和分析函数的 OVER 写法。三个窗口重写辅助名列为内部实现。 |
| 手册函数与分析章节 | 8 个标量函数章节中 200 种不同的手册写法、10 个聚合页面和 15 个公开分析函数章节。按参数、结果、空值、窗口和组件条件编写中文正文。 |
| Hive ESRI 可选空间模块 | 81 个注册名，手册的 95 处类型声明（94 种不同的参数写法）。`ST_Point(wkt)` 另由该版本查询样例印证。合并外层文档给出的可变参数签名时，以具体包装器的参数上限为准。 |
| SQL 语法、类型和运算 | `sql-parser.cup` 的只读查询产生式、语言参考中 144 个语句或选项子页、运算符的 16 个子章、标量与复合类型、别名、常量、采样、集合展开及 Iceberg 历史和元数据查询。与 SELECT 无关的 DDL、DML、管理命令和设置列明边界。 |

4.5.0 的公开注册表、解析器或同标签测试可纠正手册中的简写。例如 `REAL` 被词法器映射为 DOUBLE，`NTH_VALUE` 仅出现在隐藏的手册草稿里，`AI_GENERATE_TEXT` 实际有六个字符串参数。Hive ESRI 在配置启用、且构建包含实现时才注册。Apache Hive 3 的另一兼容构建该入口为空。[标量注册](https://github.com/apache/impala/blob/4.5.0/common/function-registry/impala_functions.py) · [聚合与可选模块注册](https://github.com/apache/impala/blob/4.5.0/fe/src/main/java/org/apache/impala/catalog/BuiltinsDb.java) · [查询语法](https://github.com/apache/impala/blob/4.5.0/fe/src/main/cup/sql-parser.cup) · [兼容构建](https://github.com/apache/impala/blob/4.5.0/fe/src/compat-apache-hive-3/java/org/apache/impala/compat/HiveEsriGeospatialBuiltins.java)

## 复核与执行边界

在仓库根目录运行 `uv run python tests/ai-service/dialect-coverage/audit-impala.py /path/to/impala-4.5.0`。源目录只读，脚本不使用网络。该版本复核通过，1,963 项对照（含 179 条边界）均有来源，35 篇正文均有对应记录。[对照复核脚本](audit-impala.py)

宿主使用 Java 21 的生产 `AiQueryDialect` 和 `DialectGuideTools`。基线无 Impala 目录，新增资源后，按 502 个名称和目标专题组合检索均可从分页目录找到指定 ID，并逐篇读取 35 篇正文。中文查询「跨年」「并列名次」「递归」「数组展开」「近似基数」均命中预期专题。月份模板展开为 `TRUNC(date_column, 'MM')`。切到跨源后，Calcite 拒绝读取 Impala 专有的数组展开专题。

当前 DataEase 环境没有登记 Impala 数据源。分页、反连接、分组集、累计额和跨年样本有按 4.5.0 文档给出的预期行，实库 SQL、计算字段数据库预览、实际 ESRI 组件与真实模型主动查阅仍待相应环境验证。[Apache Impala 官方查询样本](https://github.com/apache/impala/tree/4.5.0/testdata/workloads/functional-query/queries/QueryTest)
