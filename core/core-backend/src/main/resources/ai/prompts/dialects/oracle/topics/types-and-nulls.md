# Oracle Database 19c 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

使用 NUMBER(p,s) 保存十进制精度，DATE 含时、分、秒。TIMESTAMP 可带更高小数秒精度。字符串字面量用单引号，日期常量用 DATE '2025-01-04'。空字符串会被解释为 NULL。拼接用 ||，条件表达式 CASE 的各分支应能转换到兼容类型。

```sql
SELECT DISTINCT department_id FROM employees WHERE department_id IS NOT NULL
```
