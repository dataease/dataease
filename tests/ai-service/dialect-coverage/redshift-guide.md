# Amazon Redshift 只读方言对照

Amazon Redshift 原生 SQL。核对日期为 2026-12-01，依据为[Amazon Redshift Database Developer Guide](https://docs.aws.amazon.com/redshift/latest/dg/c_SQL_reference.html) 的函数导航、SQL 命令、格式与节点限制。

[逐项来源表](redshift.tsv) 包含 395 条映射记录，其中 8 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 32 篇专题。

从 c_SQL_functions 导航按函数页和别名页回查，另列 SELECT 子句、窗口、统计、SUPER 和空间函数。GROUP BY 多层级、排序聚合及日期函数遵循 Redshift 规则。Leader node、空间/Catalog/Spectrum 等有部署与数据类型要求。服务手册滚动更新，需记下验收集群的版本与部署形态。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

本机无 Redshift 集群或 Serverless workgroup，未执行业务查询。
