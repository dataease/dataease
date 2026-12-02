# Oracle Database 19c 只读方言对照

Oracle 单源关系查询。核对日期为 2026-12-01，依据为[Oracle Database 19c SQL Language Reference](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/) 和 [19c PL/SQL Packages and Types Reference](https://docs.oracle.com/en/database/oracle/oracle-database/19/arpls/)。

[逐项来源表](oracle.tsv) 包含 409 条映射记录，其中 4 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 28 篇专题。

对照 SQL 函数页与 SELECT、表达式、类型和条件的语法图文本，含线性回归等一页多函数、对象/层次、分析、模式匹配、XML、可选挖掘和 OLAP，以及库内 LOB 和文字相似度包函数。Oracle SQL 返回类型可能随参数与 RETURNING 子句变化。附加包的安装和 EXECUTE 权限取决于实例。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

缺 Oracle 实例。须复核 19c 会话字符集、时区、NLS，以及所选包或组件的执行权限。

分页专题分别为 11g 和 12c 起的连接提供可复制示例。前者在内层计算 ROW_NUMBER 并在外层筛选行号，后者使用 row_limiting_clause。两者都要求稳定排序。服务端版本未知时，通用正文给出可用于 11g 和 19c 的行号写法。[Oracle ROW_NUMBER](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/ROW_NUMBER.html) · [Oracle SELECT 的行数限制](https://docs.oracle.com/en/database/oracle/oracle-database/12.2/sqlrf/SELECT.html)
