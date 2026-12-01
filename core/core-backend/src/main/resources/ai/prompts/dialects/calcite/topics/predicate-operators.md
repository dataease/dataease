# Calcite 比较、算术、正则匹配与时间段谓词

> 写 WHERE、JOIN、CASE 条件，判断 NULL、范围、文本模式、子查询或时间段是否重叠时读。

`=`、`<>`、`<`、`<=`、`>`、`>=` 比较可转换到公共类型的两个值，返回 BOOLEAN。NULL 参与普通比较得到 UNKNOWN，
WHERE、HAVING、ON 仅保留 TRUE。用 IS NULL / IS NOT NULL 测空。`a IS NOT DISTINCT FROM b`
在两值同为 NULL 时也为 TRUE，IS DISTINCT FROM 是反向测试。

`x [NOT] BETWEEN [ASYMMETRIC | SYMMETRIC] low AND high` 包含两个端点，SYMMETRIC 可交换端点。
实测 `3 BETWEEN SYMMETRIC 4 AND 2` 为 TRUE。`x [NOT] IN (a,b,...)` 也可接单列子查询；右侧含
NULL 且无命中时为 UNKNOWN。比较量词 SOME 与 ANY 表示至少一个，ALL 表示全部。空输入上 SOME 为 FALSE，ALL 为
TRUE。EXISTS 测子查询有行，UNIQUE 判断子查询是否存在完全非空的重复行。

AND、OR、NOT 接受布尔值。如 `FALSE AND NULL` 为 FALSE。`b IS [NOT] TRUE`、`IS [NOT] FALSE`
、`IS [NOT] UNKNOWN` 都给出确定的 TRUE 或 FALSE。CASE 既可按值比较，也可按条件分支，如
`CASE WHEN qty > 0 THEN '有货' ELSE '无货' END`。分支结果需能转换到公共类型，省略 ELSE 且没有命中时返回
NULL。

`s [NOT] LIKE pattern [ESCAPE ch]` 使用 % 匹配任意长度、_ 匹配一个字符。ILIKE 忽略大小写，实测
`'bY' ILIKE 'B%'` 为 TRUE。SIMILAR TO 使用 SQL 正则表达式，RLIKE 使用正则查找；
`'abc' RLIKE 'a'` 为 TRUE。这两种形式均有 NOT 反向写法。POSIX 运算符 ~、~*、!~、!~* 在本宿主默认词法中不可用。

一元 +、- 表示正负号，二元 +、-、*、/ 接受数值。整数除法会受操作数类型影响，需保留比例时先转换为 DECIMAL 或 DOUBLE。字符或二进制
`a || b` 拼接两个同类值。本配置拒绝百分号取余、!=、<=> 和 ::，分别用 `MOD(a,b)`、`<>`、
`IS NOT DISTINCT FROM`、`CAST(x AS type)`。

复合表达式的结合顺序从紧到松是字段访问/集合下标、一元符号、乘除与拼接、加减、范围或模式判断、比较、IS 检查、NOT、AND、OR。混合算术、拼接和比较时，
用括号显式表达业务顺序。

时间段可由 `(起点, 终点)` 或 `(起点, 间隔)` 构造。OVERLAPS 判断相交，CONTAINS 判断包含时间点或另一时间段，EQUALS
要求两个端点相同。PRECEDES / SUCCEEDS 判断先后，IMMEDIATELY PRECEDES / IMMEDIATELY SUCCEEDS
要求相邻端点相等。实测下式返回 TRUE。

```sql
SELECT (DATE '2024-01-01', DATE '2024-01-15') OVERLAPS
       (DATE '2024-01-04', INTERVAL '2' DAY)
```

来源为
[Calcite 1.35.0 运算符](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
