# 查询表达式与运算符 · Hex 至 Query

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Hex、Interval qualifier、Join specification、Name、Operand、Query。

## Hex

`[' ' [...]] { { digit | a-f | A-F } [' ' [...]] { digit | a-f | A-F } [' ' [...]] } [...]`

两位十六进制数表示一个字节，可按字节留空格。

示例 `X'CA FE'`。本例返回 `BINARY VARYING`，`X'CAFE'`。

## Interval qualifier

`YEAR [(precisionInt)] [ TO MONTH ] | MONTH [(precisionInt)] | DAY [(precisionInt)] [ TO { HOUR | MINUTE | SECOND [(scaleInt)] } ] | HOUR [(precisionInt)] [ TO { MINUTE | SECOND [(scaleInt)] } ] | MINUTE [(precisionInt)] [ TO SECOND [(scaleInt)] ] | SECOND [(precisionInt [, scaleInt])]`

指定日期时间差要采用的区间类别与精度，例如年月差或日时分秒差。 该版本 JDBC 元数据曾报告 INTERVAL DAY，以返回区间自身的限定符为准。

示例 `(DATE '2024-02-01' - DATE '2024-01-01') MONTH`。本例的值为 `INTERVAL MONTH`，`INTERVAL '1' MONTH`。

## Join specification

`ON expression | USING (columnName [,...])`

ON 接受任意布尔条件。USING 按同名列等值连接并合并相应列。

示例 `SELECT a.x FROM (VALUES (2),(3)) a(x) JOIN (VALUES (2)) b(x) USING(x)`。本例返回 `INTEGER`，`2`。

## Name

`{ { A-Z|_ } [ { A-Z|_|0-9 } [...] ] } | quotedName`

未加引号的标识符宜由字母、数字、下划线组成。模式名、表名或列名按元数据逐段处理。

示例 `SELECT t.amount FROM (VALUES (3)) t(amount)`。本例返回 `INTEGER`，`3`。

## Operand

`term [|| term ...]`

双竖线拼接文本、二进制串或数组，也支持向数组首尾增添元素。

示例 `'ab' || 'cd'`。本例返回 `CHARACTER VARYING`，`abcd`。

## Query

`select | explicitTable | tableValue`

SELECT、TABLE、VALUES 都能产生关系，可作为派生表或标量子查询使用。

示例 `SELECT X FROM SYSTEM_RANGE(1,3) ORDER BY X`。本例返回 `BIGINT`，`1 / 2 / 3`。
