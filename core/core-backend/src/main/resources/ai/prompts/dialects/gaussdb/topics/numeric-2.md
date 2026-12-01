# GaussDB 数值函数（numeric_gt_text 至 width_bucket）

> 四舍五入、整除、舍入、小数位、对数和三角函数时读。

### numeric_gt_text

- `numeric_gt_text(numeric, text)` → boolean。

### numeric_le_text

- `numeric_le_text(numeric, text)` → boolean。

### numeric_lt_text

- `numeric_lt_text(numeric, text)` → boolean。

### numeric_ne_text

- `numeric_ne_text(numeric, text)` → boolean。

### oid

- `oid(in)` → oid。

### pi

- `pi()` → double precision。返回圆周率。示例 `PI()`。

### power

- `power(a double precision or numeric, b double precision or numeric)` 计算幂，如 POWER(3,4) 得 81。示例 `POWER(8, 3)`。

### radians

- `radians(dp)` → double precision。将角度换成弧度。示例 `RADIANS(0.5)`。

### rand

- `rand([seed])` → double。关联设置 sql_compatibility。

### random

- `random()` → double precision。

### remainder

- `remainder(x,y)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。

### round

- `round(x)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。显式写出实参类型。日期重载按日期粒度处理；数值重载按精度处理。
- `round(v numeric, s int)` → numeric。关联设置 a_format_dev_version, a_format_version。显式写出实参类型。日期重载按日期粒度处理；数值重载按精度处理。

### sign

- `sign(x)` 区分负、零、正值。示例 `SIGN(0.5)`。

### sin

- `sin(x)` → double precision。用弧度计算三角函数。示例 `SIN(0.5)`。

### sinh

- `sinh(x)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。计算双曲函数。示例 `SINH(0.5)`。

### sqrt

- `sqrt(x)` → 同输入类型。取平方根，实数结果要求输入非负。示例 `SQRT(0.5)`。

### tan

- `tan(x)` → double precision。用弧度计算三角函数。示例 `TAN(0.5)`。

### tanh

- `tanh(x)` → 同输入类型。关联设置 a_format_dev_version, a_format_version。计算双曲函数。示例 `TANH(0.5)`。

### text_eq_bigint

- `text_eq_bigint(text, bigint)` → boolean。

### text_eq_numeric

- `text_eq_numeric(text, numeric)` → boolean。

### text_ge_bigint

- `text_ge_bigint(text, bigint)` → boolean。

### text_ge_numeric

- `text_ge_numeric(text, numeric)` → boolean。

### text_gt_bigint

- `text_gt_bigint(text, bigint)` → boolean。

### text_gt_numeric

- `text_gt_numeric(text, numeric)` → boolean。

### text_le_bigint

- `text_le_bigint(text, bigint)` → boolean。

### text_le_numeric

- `text_le_numeric(text, numeric)` → boolean。

### text_lt_bigint

- `text_lt_bigint(text, bigint)` → boolean。

### text_lt_numeric

- `text_lt_numeric(text, numeric)` → boolean。

### text_ne_bigint

- `text_ne_bigint(text, bigint)` → boolean。

### text_ne_numeric

- `text_ne_numeric(text, numeric)` → boolean。

### trunc

- `trunc(x)` → 同输入类型。按小数位截断。与 ROUND 相比，保留位不因下一位而进位。
- `trunc(v numeric, s int)` → numeric。关联设置 a_format_dev_version, a_format_version。按小数位截断。与 ROUND 相比，保留位不因下一位而进位。

### width_bucket

- `width_bucket(op numeric, b1 numeric, b2 numeric, count int)` → int。按上下界和桶数或有序边界数组对值分桶。
- `width_bucket(op dp, b1 dp, b2 dp, count int)` → int。按上下界和桶数或有序边界数组对值分桶。

[华为云 GaussDB 集中式 V2.0-8.x · 数字操作函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2014.html)
