# GaussDB 表达式、三值逻辑与类型解析

> 排查 NULL 筛选、隐式转换、字符序、行比较和间隔字面量时读。

SQL 中 TRUE、FALSE、NULL 分别表示真、假、未知。WHERE 仅保留真。优先级为 NOT、AND、OR；组合业务条件时可用括号显式分组。列是否为空用 IS NULL。CASE 的各值分支需要能解析到兼容的结果类型，数值与文本混合时显式 CAST。UNION 对各列独立解析共同类型。

```sql
SELECT (FALSE AND NULL) AS rejected, (TRUE OR NULL) AS accepted,
       CASE WHEN 3 > 1 THEN CAST(8 AS NUMERIC) ELSE NULL END AS amount
```

结果依次是假、真和数值 8。比较可用 `<`、`<=`、`=`、`<>`、`!=`、`^=`、`>=`、`>`。两侧类型须可比较。行构造器可组合多个字段；向数组展开条件可用 `4 = ANY(ARRAY[2,4,7])`。ALL 要求所有元素满足条件，ANY/SOME 只要有一个元素满足；空集和含 NULL 的集合要分别核对。

`TIMESTAMP '2025-01-31' + INTERVAL '1 day'` 跨入 2 月。处理月间隔时月份天数可能改变结果。字符串比较、排序、分组和去重会受到有效字符序影响。函数重载或运算符不明确时为未知类型字面量和 NULL 补充 CAST，再检查当前会话适用的重载。

[逻辑操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0356.html) · [比较操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0357.html) · [简单表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0419.html) · [条件表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0420.html) · [子查询表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0421.html) · [数组表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0422.html) · [行表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0423.html) · [时间间隔表达式](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0424.html) · [概述](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0427.html) · [操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0428.html) · [函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0429.html) · [UNION，CASE和相关构造](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0431.html) · [字符类型表达式的字符集和字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1674.html) · [字符集和字符序合并规则](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1675.html)
