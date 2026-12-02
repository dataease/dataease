# Oracle Database 19c 只读方言对照

Oracle 单源关系查询。核对日期为 2026-12-01，依据为[Oracle Database 19c SQL Language Reference](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/) 和 [19c PL/SQL Packages and Types Reference](https://docs.oracle.com/en/database/oracle/oracle-database/19/arpls/)。

[逐项来源表](oracle.tsv) 包含 409 条映射记录，其中 4 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 28 篇专题。

对照 SQL 函数页与 SELECT、表达式、类型和条件的语法图文本，含线性回归等一页多函数、对象/层次、分析、模式匹配、XML、可选挖掘和 OLAP，以及库内 LOB 和文字相似度包函数。Oracle SQL 返回类型可能随参数与 RETURNING 子句变化。附加包的安装和 EXECUTE 权限取决于实例。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

在 Oracle Database 12.2.0.1.0 上，两次独立的真实模型提问分别自然触发和明确要求查阅分页专题。两次都读到 12c 起的正文，生成的 `OFFSET … FETCH` 查询原样在 DE 预览中返回第二页订单 3、4。自然提问时还返回了日期和金额，明确要求只返回订单号时列数符合要求。按月汇总再计算累计额得到 2024-01 为 7、累计 7，2025-01 为 25、累计 32，2025-02 为 4、累计 36。计算字段 `ABS([金额])` 经字段绑定后实际预览为 -10 → 10、25 → 25。11g 版本选择由回归覆盖。19c 专属特性和可选组件另按版本与部署核对。

分页专题分别为 11g 和 12c 起的连接提供可复制示例。前者在内层计算 ROW_NUMBER 并在外层筛选行号，后者使用 row_limiting_clause。两者都要求稳定排序。服务端版本未知时，通用正文给出可用于 11g 和 19c 的行号写法。[Oracle ROW_NUMBER](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/ROW_NUMBER.html) · [Oracle SELECT 的行数限制](https://docs.oracle.com/en/database/oracle/oracle-database/12.2/sqlrf/SELECT.html)

同一 12.2 实例对 `JSON_MERGEPATCH` 返回 `ORA-00904`，`JSON_VALUE(... RETURNING NUMBER)` 返回数值 1。`ref-oracle-sql` 已注明 `JSON_MERGEPATCH` 与 `JSON_SERIALIZE` 从 19c 起提供。[Oracle 19c JSON 新功能](https://docs.oracle.com/en/database/oracle/oracle-database/19/adjsn/changes.html)
