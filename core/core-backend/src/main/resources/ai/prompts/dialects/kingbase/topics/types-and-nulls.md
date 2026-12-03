# KingbaseES V8 类型、字面量与空值

> 选择金额精度、转换数据类型、区分空字符串与 SQL NULL，或比较 COALESCE、ISNULL、NVL 的模式边界时读。

DataEase 直连始终优先 PostgreSQL 写法。
列的物理类型与实例模式决定转换方向。金额文本可用 `CAST(NULLIF(amount_text, '') AS numeric(8,2))`，
空串和 SQL NULL 均得到 NULL，'12.345' 得 12.35。显示缺省值时用 COALESCE；只有业务上确实把缺失金额记为零时才补零。

```sql
SELECT CAST(3 AS numeric) / NULLIF(2, 0) AS ratio,
       CAST(3 AS numeric) / NULLIF(0, 0) AS missing_ratio
```

结果是 1.5 和 NULL。KingbaseES V9 的 PG 和 SQL Server 两个实测模式都区分空字符串与 SQL NULL。
二参 `ISNULL(CAST(NULL AS int),7)` 在该 SQL Server 模式返回 7，PG 模式没有此签名；
二参 NVL(int,int) 在这两个实例都没有匹配签名。
即使已知模式，空值替代仍优先 COALESCE；若 PostgreSQL 写法及其等价表达式都不能满足要求，再核对当前模式和版本，尝试专用语法。
DATE、TIMESTAMP、带时区时间戳的分组边界见 date 专题。

计算字段可用 `ABS([金额])` 绑定数据集的数值字段；模式专有函数属于原生 SQL，请按编辑器清单选择公式。
