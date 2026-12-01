# GaussDB 集合生成

> 按整数或日期步长生成多行时读。

例如 `SELECT * FROM generate_series(2,6,2)` 返回 2、4、6 三行。

### generate_series

- `generate_series(start, stop)` → setof int / setof bigint / setof numeric（依输入或兼容配置）。每个步长产生一行，抵达终点时包含终点。 例如 `SELECT * FROM generate_series(3,9,3)` 返回 3、6、9。
- `generate_series(start, stop, step)` → setof int / setof bigint / setof numeric（依输入或兼容配置）。每个步长产生一行，抵达终点时包含终点。 例如 `SELECT * FROM generate_series(3,9,3)` 返回 3、6、9。
- `generate_series(start, stop, step interval)` → setof timestamp。每个步长产生一行，抵达终点时包含终点。 例如 `SELECT * FROM generate_series(3,9,3)` 返回 3、6、9。

### gs_search_function_with_name

- `gs_search_function_with_name(funcname)` → setof oid。

[华为云 GaussDB 集中式 V2.0-8.x · 序列号生成函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2048.html)
