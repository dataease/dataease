# GaussDB 集中式 V2.0-8.x 查询参考对照

DataEase 的直接连接类型是 `gaussdb`。连接配置使用华为驱动 `com.huawei.gaussdb.jdbc.Driver` 和 `jdbc:gaussdb://`，可填写当前 schema。单源 Provider 与两个助手均按 PostgreSQL 方言生成。实例兼容模式会影响部分函数的签名和执行结果，生成方言仍为 PostgreSQL。专题 `connection` 提供读取部署、版本与当前模式的 SQL，跨源画布使用宿主的 Calcite 目录。

## 资料和范围

2026-12-01 核对华为云中文《开发指南（集中式_V2.0-8.x）》的查询语法、类型、表达式、运算符和函数。由产品索引读取 161 篇 Markdown 叶章节，另核对 SELECT 的综合语法页。厂商另列分布式开发指南和 M-Compatibility 开发指南。本对照以集中式主开发指南为基线。A、B 等兼容模式的连接沿用相同的 PostgreSQL 生成规则；各函数按厂商针对实际版本和模式列出的签名、参数及结果条件选用。[产品索引](https://support.huaweicloud.com/gaussdb/llms.txt) · [SELECT 综合语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html)

产品索引原始字节的 SHA-256 为 `339ab55a8716150b5b07048629f4c9cb2a8cc51fe188548116bb9678e003140b`。逐项索引的四列为章节、厂商条目、专题 ID 或处理状态、厂商章节 URL。同名函数、不同运算对象、显式重载或别名可能对应多行。各行共享本页的版本和检索日期。[逐项索引](gaussdb.tsv)

| 处理状态 | 对照行数 | 含义 |
| --- | ---: | --- |
| 专题 ID | 1,427 | 对应可由助手读取的正文。有签名的条目依据 GaussDB 本节和示例核对。 |
| 范围外 | 2,418 | 包括备份、复制、修复、审计、性能监控、动态执行，以及厂商列为内部或当前不可用的接口。即使可以通过 SELECT 调用，数据库运维接口也仅列在对照表。 |
| 待核 | 1,286 | 全部来自 PostgreSQL 兼容附表，同版资料尚不足以确认具体函数或运算符的输入、结果与启用条件。 |
| 合计 | 5,131 | 同一条目可以同时在专门章节和兼容附表出现。 |

复查有独立正文的 410 项后，`textlen(text)` 和 `pg_collation_for(any)` 进入文本字段专题。剩余 408 项按厂商载明的用途逐项归档。例如 `pg_logical_slot_peek_changes` 读取复制数据却不会推进槽位，`pg_logical_slot_get_changes` 会推进槽位，两者都用于逻辑复制。另有重置参数、离线校验要求、PDB 禁用、厂商内部调用和当前版本不可用等区别，见各行来源。运维相关的 SQL 示范已从模型目录移除。[其它函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0394.html) · [逐项索引](gaussdb.tsv)

兼容附表和行表达式白名单只给出名称或 OID。使用本版本给出签名、语义或语法规则的章节作第二来源。例如字符处理章节确认 `character_length(string)`，范围章节明确六种内建范围都有同名二参和三参构造器。对于 `array_fill`、`enum_range`、`factorial` 等只有名字的条目，以及同名类型已收录却缺少独立函数证据的条目，继续保留待核状态。[兼容附表](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2064.html) · [行表达式函数白名单](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1712.html) · [字符处理函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html) · [范围类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0345.html)

维护者可在目标集中式实例记录版本、兼容模式后，按待核名称查出该实例实际注册的各个重载，再选业务样例验证 NULL、边界值和返回类型。以下示例读取系统目录；查询返回零行也应连同版本留档。[PG_PROC](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0938.html) · [函数签名和返回类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2054.html)

```sql
SELECT n.nspname, p.proname, p.oid,
       pg_catalog.pg_get_function_identity_arguments(p.oid) AS identity_arguments,
       pg_catalog.pg_get_function_result(p.oid) AS result
FROM pg_catalog.pg_proc p
JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'pg_catalog'
  AND p.proname IN ('array_fill', 'enum_range', 'factorial')
ORDER BY p.proname, p.oid
```

核验操作符重载时，还需查 `pg_operator` 的 `oprleft`、`oprright`、`oprresult` 和 `oprcode`。登记参数类型及业务可使用的操作符写法；实现函数是否对用户开放，另以厂商内部接口说明和目标库执行权限核对。[PG_OPERATOR](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0935.html) · [内部函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0408.html)

手册个别章节标题只写空括号，具体实参见表格或示例。例如日期分量函数在 B 5.7/s1 下可接受日期时间表达式，窗口函数需要结合参数语法和 OVER 子句。VARIANCE 的标题有排版错误，正文和 SQL 示例均支持单个表达式。HLL 的一元基数运算符页标注整型，类型页示例中出现小数估值，绑定结果类型前需用目标实例确认。[时间函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) · [窗口函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2046.html) · [聚集函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2044.html) · [HLL 运算符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2039.html) · [HLL 类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0344.html)

## 验证边界

`connection` 修订后继续独立维护。正文把 GaussDB 的部署形态和 `sql_compatibility` 与两助手的生成规则放在一起，覆盖已知及未知模式。PostgreSQL 的 `postgresql-baseline` 核对已启用扩展，KingbaseES 的模式取自 `database_mode`。三者诊断对象不同。这篇没有引用年月模板。商业集中式 V2.0-8.x 的查询结果仍待对应实例验证。[Provider 方言选择](../../../sdk/extensions/extensions-datasource/src/main/java/io/dataease/extensions/datasource/provider/Provider.java) · [GaussDB 时间函数的模式条件](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html)

通过正式的方言解析、目录和正文工具分 10 页读取全部 77 篇。按自然年月、DATE_TRUNC、DISTINCT ON、hll_add_agg、TIMESTAMPDIFF、数组下标、PREDICT BY、jsonb_exists_all、textlen、pg_collation_for 和 tstzrange 逐一检索并读取对应写法。切换到跨源时，GaussDB 专用的 HLL 聚合和 SELECT 子句专题均返回 Calcite 的 UNKNOWN_TOPIC。另查 11 个退役专题 ID，并检索 8 个运维或动态执行签名，业务目录均未返回对应正文。上述检查使用本地 Java 工具调用。

已用 openGauss 5.0.0 A 模式执行跨年月汇总、窗口和计算字段预览。告诉 SQL 助手当前连接为 A 模式后，真实模型读取 `connection` 专题，说明 DE 按 PostgreSQL 生成，给出的筛选 SQL 原样运行返回 2025-01-02 和金额 25。商业 GaussDB 集中式 8.x 仍需对应实例核对本表中的签名、样例结果和字段绑定后的预览，尤其是 PostgreSQL 兼容附表的待核项。
