# GaussDB 聚集函数（stddev_pop 至 wm_concat）

> 求和、去重计数、拼接分组、分位数或样本方差时读。

### stddev_pop

- `stddev_pop(expression)` → double precision / numeric（依输入或兼容配置）。选择总体或样本统计量；样本量过小时注意 NULL。示例 `STDDEV_POP(amount)`。

### stddev_samp

- `stddev_samp(expression)` → double precision / numeric（依输入或兼容配置）。输入浮点数时输出 DOUBLE PRECISION，其他数值返回 NUMERIC。对样本量小于 2 的分组单独处理。示例 `STDDEV_SAMP(amount)`。

### string_agg

- `string_agg(expression, delimiter)` → 同输入类型。把一组非空字符串连接为文本。 例如 `STRING_AGG(item, ',' ORDER BY item)`。

### sum

- `sum(expression)` SMALLINT 和 INT 汇总为 BIGINT，BIGINT 汇总为 NUMBER，浮点数汇总为 DOUBLE PRECISION。示例 `SUM(amount)`。

### var_pop

- `var_pop(expression)` → double precision / numeric（依输入或兼容配置）。选择总体或样本统计量；样本量过小时注意 NULL。示例 `VAR_POP(amount)`。

### var_samp

- `var_samp(expression)` → double precision / numeric（依输入或兼容配置）。选择总体或样本统计量；样本量过小时注意 NULL。示例 `VAR_SAMP(amount)`。

### variance

- `variance(expression)` → double precision / numeric（依输入或兼容配置）。是 VAR_SAMP 的别名。 例如 `VARIANCE(amount)` 计算非空金额的样本方差。

### wm_concat

- `wm_concat(expression)` → text。把组内多行合并为文本，分隔符、排序和模式须匹配所选函数。

[华为云 GaussDB 集中式 V2.0-8.x · 聚集函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2044.html)
