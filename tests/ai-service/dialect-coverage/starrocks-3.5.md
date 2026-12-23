# StarRocks 3.5 只读 SQL 方言

原生单源连接使用 StarRocks 的 `starrocks` 资源，跨源画布使用 Calcite。官方手册基线为 StarRocks 3.5 分支提交 `0f3878282804276a7d0fe9108dc4f49ce59212c3`。[英文参考目录](https://github.com/StarRocks/starrocks/tree/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference) · [中文参考目录](https://github.com/StarRocks/starrocks/tree/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/zh/sql-reference) · [来源对账表](starrocks.tsv) · [45 篇运行时专题](../../../core/core-backend/src/main/resources/ai/prompts/dialects/starrocks/topics)

## 来源与维护

| 对照对象 | 结果 |
| --- | --- |
| `sql-functions`、`data-types` 和查询语法页 `sql-statements/table_bucket_part_index/SELECT.md` | 对照两个语言版本的 Markdown 和 MDX，英文 450 页，中文 448 页，按相对路径合并后为 450 页。 |
| 正文与映射 | 503 行来源记录，467 行指向专题，36 行说明边界。索引可回查 464 个不同的“专题 ID、正文标题”组合。三个百分位函数的 MDX 重定向分别映射到对应聚合正文。 |
| 查询示例 | 逐项正文中标记了 224 条单语句示例。连接、分组和窗口示例使用能说明字段关系的业务表名，实际运行时替换为连接中的表和列。 |
| 编辑器边界 | 目录导航、UDF 定义及部署、外部文件读写、延迟函数和运维查询报告在索引中列明。 |

维护时先枚举文件和 MDX 的导入目标，再检查 SELECT 与 Window functions 页中的谓词、连接、窗口小节。窗口章节的方差、标准差、协方差与相关系数标题没有括号。QUALIFY 是过滤窗口结果的子句，在 3.5 中可配合 ROW_NUMBER、RANK、DENSE_RANK。源页的语法与可执行样例应分别阅读；如 ADD_MONTHS、DAYOFWEEK_ISO、RADIANS 的语法块与成功示例拼写不同，正文采用示例中实际使用的拼写。更新后按分类及条目排序，逐个比对资源正文的三级标题和固定提交上的来源路径或锚点。[SELECT 语法与示例](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-statements/table_bucket_part_index/SELECT.md) · [窗口函数与 QUALIFY](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/Window_function.md)

## 已有验证与实库复核

Java 21 的宿主资源解析器成功读回 45 篇，464 个正文标题与 TSV 双向一致。受控 SQL 编辑器已检索并读取 `date`，应用了 `DATE_TRUNC('month', order_date)` 的分组建议。受控计算字段编辑器也读到了同篇，公式白名单拒绝 `MONTH` 后接受 `ABS([金额])`，预览返回零行。

在官方 StarRocks 3.5.21 单节点 FE/BE 上回放 SQL 编辑器草稿和计算字段草稿。正式 DataEase Provider 返回三个月初及金额（2024-01-01 为 10，2025-01-01 为 25，2025-11-01 为 7）。按订单号稳定分页，第二页两行的累计额为 35、42。原生 DAYOFWEEK_ISO 对 2025-01-05 返回 7，BITMAP_COUNT(TO_BITMAP(42)) 返回 1。ABS 草稿通过正式预览，四行返回 10、20、5、7。手动 MONTH 预览返回 1、1、1、11，计算字段助手保持当前静态函数校验。浏览器使用受控的模型调用序列。
