# Apache Doris 3.x 只读 SQL 方言

DataEase 的原生单源连接使用 `doris`，跨源画布使用 Calcite。此索引按 Apache Doris 的 3.x SQL 手册维护，依据是 doris-website 提交 `305feb4bd219af92f930c2a57aa18d355611da8e`。[英文手册目录](https://github.com/apache/doris-website/tree/305feb4bd219af92f930c2a57aa18d355611da8e/versioned_docs/version-3.x/sql-manual) · [中文手册目录](https://github.com/apache/doris-website/tree/305feb4bd219af92f930c2a57aa18d355611da8e/i18n/zh-CN/docusaurus-plugin-content-docs/version-3.x/sql-manual) · [来源对账表](doris.tsv) · [54 篇运行时专题](../../../core/core-backend/src/main/resources/ai/prompts/dialects/doris/topics)

## 来源与维护

| 对照对象 | 结果 |
| --- | --- |
| `sql-functions`、`basic-element`、`sql-statements/data-query` | 检查两种语言的全部 Markdown 和 MDX。英文 585 页，中文 584 页，按相对路径合并后为 586 页。中文目录单独刊载了 MURMUR_HASH3_64_V2。 |
| 正文与映射 | 690 行来源记录，677 行指向专题，13 行说明边界。共有 664 个不同的“专题 ID、正文标题”组合。部分旧草稿、别名或族函数共用一份正式说明，不同来源各留一行。 |
| 查询示例 | 逐项正文中标记了 400 条单语句示例。聚合、窗口和分区示例中的业务表名、分区名和 Tablet 编号需要替换为连接中可用的值。 |
| 编辑器边界 | 赋值、主动连接外部文件、透传任意 SQL、集群作业和节点运维在对账表中列明。已有外部表的元数据函数注明对应 Catalog 的条件。 |

更新手册版本时，在相同的三段目录中重新枚举两个语言版本，保留文件后缀；逐页检查新增、移除以及仅有标题的草稿。JSON_EXTRACT、JSON_PARSE 族的真实参数与行为在族页，字符串目录的 WEEK_CEIL、WEEK_FLOOR 草稿则指向日期函数正文。别名还要核对 Alias 小节、Syntax 中的多个拼写和实际样例。按分类及条目名称排序对账表后，以正式的 `DatasourceAiTopic.parse` 展开日期模板并读取每篇，逐项比对 TSV 的专题 ID 与三级标题。[JSON_EXTRACT 族](https://github.com/apache/doris-website/blob/305feb4bd219af92f930c2a57aa18d355611da8e/versioned_docs/version-3.x/sql-manual/sql-functions/scalar-functions/json-functions/json-extract.md) · [JSON_PARSE 族](https://github.com/apache/doris-website/blob/305feb4bd219af92f930c2a57aa18d355611da8e/versioned_docs/version-3.x/sql-manual/sql-functions/scalar-functions/json-functions/json-parse.md)

## 已有验证与实库复核

Java 21 的宿主资源解析器成功读回 54 篇，664 个正文标题与 TSV 双向一致。受控 SQL 编辑器已检索并读取 `date`，应用了 `DATE_FORMAT(order_date, '%Y-%m')` 的分组建议。受控计算字段编辑器也读到了同篇，公式白名单拒绝 `MONTH` 后接受 `ABS([金额])`，预览返回零行。

在官方 fe-3.0.8、be-3.0.8 镜像上运行，FE 与 BE 自报版本均为 doris-3.0.8-rc01-09b0cc49a6。通过正式 DataEase Provider 核对了三个自然月的金额 10、25、7，第二页两个订单的累计额为 35、42。JSON_EXTRACT_INT 对 {"n":42} 的 $.n 路径返回 42；NUMBERS("number"="4") 的 number 总和为 6。计算字段助手的 ABS 通过预览，四笔结果 10、20、5、7。手动 MONTH 返回 1、1、1、11，助手仍按现有公式门禁校验原生函数提案。浏览器使用受控的模型调用序列。
