# GaussDB 集中式 V2.0-8.x 查询参考对照

DataEase 的直接连接类型是 `gaussdb`。连接配置使用华为驱动 `com.huawei.gaussdb.jdbc.Driver` 和 `jdbc:gaussdb://`，可填写当前 schema。连接类型本身不能确定服务器版本、部署形态或 SQL 兼容模式。专题 `connection` 提供读取部署、版本与当前模式的 SQL，跨源画布使用宿主的 Calcite 目录。

## 资料和范围

2026-12-01 核对华为云中文《开发指南（集中式_V2.0-8.x）》的查询语法、类型、表达式、运算符和函数。由产品索引读取 161 篇 Markdown 叶章节，另核对 SELECT 的综合语法页。厂商另列分布式开发指南和 M-Compatibility 开发指南。本对照以集中式主开发指南为基线。A、B 等模式和版本开关按对应条目处理。[产品索引](https://support.huaweicloud.com/gaussdb/llms.txt) · [SELECT 综合语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html)

产品索引原始字节的 SHA-256 为 `339ab55a8716150b5b07048629f4c9cb2a8cc51fe188548116bb9678e003140b`。逐项索引的四列为章节、厂商条目、专题 ID 或处理状态、厂商章节 URL。同名函数、不同运算对象、显式重载或别名可能对应多行。各行共享本页的版本和检索日期。[逐项索引](gaussdb.tsv)

| 处理状态 | 对照行数 | 含义 |
| --- | ---: | --- |
| 专题 ID | 1,893 | 对应可由助手读取的正文。有签名的条目依据 GaussDB 本节和示例核对。 |
| 范围外 | 1,553 | 包括已废弃、集中式不支持、内部回调、改变状态、使用动态 SQL 或访问服务器资源的接口。理由随行登记。 |
| 待核 | 1,685 | 其中 1,275 项来自仅列名称的 PostgreSQL 兼容附表。其余 410 项主要需核对具体接口的只读性、权限、组件与重载。 |
| 合计 | 5,131 | 同一条目可以同时在专门章节和兼容附表出现。 |

兼容附表与本手册中有详细契约的条目按同名函数交叉对照。对只有名称的条目，不能由此判定所有 PostgreSQL 版本的参数、结果和可选扩展均可在 GaussDB 中使用。进一步核对需获得目标 GaussDB 版本及模式的系统目录、部署组件清单和可用实例。已归属正文也需按具体重载补充业务示例和实库返回值。[兼容附表](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2064.html)

手册个别章节标题只写空括号，具体实参见表格或示例。例如日期分量函数在 B 5.7/s1 下可接受日期时间表达式，窗口函数需要结合参数语法和 OVER 子句。VARIANCE 的标题有排版错误，正文和 SQL 示例均支持单个表达式。HLL 的一元基数运算符页标注整型，类型页示例中出现小数估值，绑定结果类型前需用目标实例确认。[时间函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) · [窗口函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2046.html) · [聚集函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2044.html) · [HLL 运算符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2039.html) · [HLL 类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0344.html)

## 验证边界

通过正式的方言解析、目录和正文工具分 13 页读取全部 101 篇。按自然年月、DATE_TRUNC、DISTINCT ON、hll_add_agg、TIMESTAMPDIFF、数组下标、PREDICT BY、jsonb_exists_all 逐一检索并读取对应写法。切换到跨源时，GaussDB 专用的 HLL 聚合和 SELECT 子句专题均返回 Calcite 的 UNKNOWN_TOPIC。该检查使用本地 Java 工具调用；模型和数据库未参与。

未接入可用的 GaussDB 集中式 8.x 实例。本表中的 SQL 和表达式结果按官方资料与合成样例标明预期，实际版本、部署和兼容模式、结果值、计算字段绑定后的数据库预览均待实测。H2 或 PostgreSQL 上执行相似语法无法核准这些差异。
