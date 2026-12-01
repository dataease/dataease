# GaussDB 数值函数（abs 至 numeric_ge_text）

> 四舍五入、整除、舍入、小数位、对数和三角函数时读。

### abs

- `abs(x)` → 同输入类型。求绝对值，独立数值例为 ABS(-12)。示例 `ABS(0.5)`。

### acos

- `acos(x)` → double precision。反三角运算，结果是弧度。示例 `ACOS(0.5)`。

### analyze_tgtype_for_event

- `analyze_tgtype_for_event(n smallint)`

### analyze_tgtype_for_type

- `analyze_tgtype_for_type(n smallint)`

### asin

- `asin(x)` → double precision。反三角运算，结果是弧度。示例 `ASIN(0.5)`。

### atan

- `atan(x)` → double precision。反三角运算，结果是弧度。示例 `ATAN(0.5)`。

### atan2

- `atan2(y, x)` → double precision。反三角运算，结果是弧度。示例 `ATAN2(8, 3)`。

### bigint_eq_text

- `bigint_eq_text(bigint, text)` → boolean。

### bigint_ge_text

- `bigint_ge_text(bigint, text)` → boolean。

### bigint_gt_text

- `bigint_gt_text(bigint, text)` → boolean。

### bigint_le_text

- `bigint_le_text(bigint, text)` → boolean。

### bigint_lt_text

- `bigint_lt_text(bigint, text)` → boolean。

### bigint_ne_text

- `bigint_ne_text(bigint, text)` → boolean。

### bitand

- `bitand(integer, integer)`

### cash_div_int1

- `cash_div_int1(money, tinyint)` → money。

### cash_mul_int1

- `cash_mul_int1(money, tinyint)` → money。

### cbrt

- `cbrt(dp)` → double precision。计算立方根。示例 `CBRT(0.5)`。

### ceil

- `ceil(x)` 向正无穷取整，CEIL(-2.7) 得 -2。示例 `CEIL(0.5)`。

### ceiling

- `ceiling(dp or numeric)` → 同输入类型。向正无穷取整，CEIL(-2.7) 得 -2。示例 `CEILING(0.5)`。

### cos

- `cos(x)` → double precision。用弧度计算三角函数。示例 `COS(0.5)`。

### cosh

- `cosh(x)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。计算双曲函数。示例 `COSH(0.5)`。

### cot

- `cot(x)` → double precision。用弧度计算三角函数。示例 `COT(0.5)`。

### degrees

- `degrees(dp)` → double precision。将弧度换成角度。示例 `DEGREES(0.5)`。

### div

- `div(y numeric, x numeric)` → numeric。计算整数商，先将零除数转换为 NULL。示例 `DIV(8, 3)`。

### exp

- `exp(x)` → 同输入类型。示例 `EXP(0.5)`。

### float4

- `float4(in)` → float4。

### float8

- `float8(in)` → float8。

### floor

- `floor(x)` → 同输入类型。向负无穷取整，FLOOR(-2.7) 得 -3。示例 `FLOOR(0.5)`。

### int1

- `int1(in)` → int1。

### int16

- `int16(in)` → int16。

### int1abs

- `int1abs(tinyint)` → tinyint。

### int1and

- `int1and(tinyint, tinyint)` → tinyint。

### int1cmp

- `int1cmp(tinyint, tinyint)` → integer。

### int1div

- `int1div(tinyint, tinyint)` → tinyint。

### int1eq

- `int1eq(tinyint, tinyint)` → boolean。

### int1ge

- `int1ge(tinyint, tinyint)` → boolean。

### int1gt

- `int1gt(tinyint, tinyint)` → boolean。

### int1inc

- `int1inc(tinyint)` → tinyint。

### int1larger

- `int1larger(tinyint, tinyint)` → tinyint。

### int1le

- `int1le(tinyint, tinyint)` → boolean。

### int1lt

- `int1lt(tinyint, tinyint)` → boolean。

### int1mi

- `int1mi(tinyint, tinyint)` → tinyint。

### int1mod

- `int1mod(tinyint, tinyint)` → tinyint。

### int1mul

- `int1mul(tinyint, tinyint)` → tinyint。

### int1ne

- `int1ne(tinyint, tinyint)` → boolean。

### int1not

- `int1not(tinyint)` → tinyint。

### int1or

- `int1or(tinyint, tinyint)` → tinyint。

### int1pl

- `int1pl(tinyint, tinyint)` → tinyint。

### int1shl

- `int1shl(tinyint, integer)` → tinyint。

### int1shr

- `int1shr(tinyint, integer)` → tinyint。

### int1smaller

- `int1smaller(tinyint, tinyint)` → tinyint。

### int1um

- `int1um(tinyint)` → smallint。

### int1xor

- `int1xor(tinyint, tinyint)` → tinyint。

### int2

- `int2(in)` → int2。

### int4

- `int4(in)` → int4。

### int8

- `int8(in)` → int8。

### ln

- `ln(x)` → 同输入类型。自然对数，实数输入取正值。示例 `LN(0.5)`。

### log

- `log(x)` → 同输入类型。计算指定底数的对数，核对签名中底数和真数的位置。
- `log(b numeric, x numeric)` → numeric。计算指定底数的对数，核对签名中底数和真数的位置。

### log10

- `log10(x)` → double precision。关联设置 sql_compatibility。计算指定底数的对数，核对签名中底数和真数的位置。示例 `LOG10(0.5)`。

### log2

- `log2(x)` → double precision。关联设置 sql_compatibility。计算指定底数的对数，核对签名中底数和真数的位置。示例 `LOG2(0.5)`。

### mod

- `mod(x,y)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。取余数，例如 MOD(17,5) 为 2。

### multiply

- `multiply(x double precision or text, y double precision or text)` → double precision。

### nanvl

- `nanvl(n2, n1)` 关联设置 a_format_dev_version, a_format_version。

### numeric

- `numeric(in)` → numeric。

### numeric_eq_text

- `numeric_eq_text(numeric, text)` → boolean。

### numeric_ge_text

- `numeric_ge_text(numeric, text)` → boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 数字操作函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2014.html)
