# KingbaseES V8 类型、字面量与空值

> 选择金额精度、转换数据类型、区分空字符串与 SQL NULL，或比较 COALESCE、ISNULL、NVL 的模式边界时读。

{{shared:pg/postgresql-first}}

{{shared:pg/amount}}

{{shared:pg/nulls-ratio}}

列的物理类型与实例模式决定转换方向。KingbaseES V9 的 PG 和 SQL Server 两个实测模式都区分空字符串与 SQL NULL。

二参 `ISNULL(CAST(NULL AS int),7)` 在该 SQL Server 模式返回 7，PG 模式没有此签名；
二参 NVL(int,int) 在这两个实例都没有匹配签名。
DATE、TIMESTAMP、带时区时间戳的分组边界见 date 专题。

计算字段可用 `ABS([金额])` 绑定数据集的数值字段；模式专有函数属于原生 SQL，请按编辑器清单选择公式。
