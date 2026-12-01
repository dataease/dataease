# @>、<@、&&、|| 与 -> 运算符的类型选择

> 需要按类型区分包含 @> / <@、重叠 &&、拼接 ||、JSON -> / ->>、全文匹配 @@ 或距离 <-> 时读。

先检查左右两侧的 SQL 类型。同一个符号在 PostgreSQL 中可代表不同操作。核心类型在 pg_catalog 直接可用。只有目标数据库已启用对应扩展时，才考虑 hstore、ltree、cube 或 pg_trgm 的重载。

- **数组**，`ARRAY[2,4] @> ARRAY[4]` 为 true。包含不计元素重复次数。&& 判断至少有一个公共元素，|| 拼接两个数组或添加元素。
- **范围与多范围**，`int4range(2,5) @> 4` 为 true。<@ 交换包含方向，&& 判断区间交集非空，-|- 判断相邻。范围的 + 合并成单个连续区间。不连续的结果用多范围。
- **JSONB**，`'{"q":[2,4]}'::jsonb @> '{"q":[4]}'::jsonb` 为 true。JSON 和 JSONB 的 -> 保持子值的 JSON 类型，->> 返回 text。JSONB 的 ? 检查顶层键或字符串数组元素，@@ 对 jsonpath 谓词求值，|| 在顶层合并对象或连接数组。
- **全文检索**，`to_tsvector('simple','red pen') @@ to_tsquery('simple','pen')` 为 true。tsquery 的 &&、||、<-> 分别组装与、或和相邻词条件。不是几何距离。
- **几何和网络**，point 的 <-> 求平面两点距离，几何 @> 表示包含。inet 的 <<= 判断子网或同一网段，&& 判断网段是否包含或重叠。bit / bytea / text 的 || 分别连接位串、字节或文本。

检索具体符号，再按结果标题中的类型族读取准确重载。显式转换字符串或空数组可消除类型歧义。

PostgreSQL 17.12，2026-12-01 核对。[数组](https://www.postgresql.org/docs/17/functions-array.html) · [范围](https://www.postgresql.org/docs/17/functions-range.html) · [JSON](https://www.postgresql.org/docs/17/functions-json.html) · [运算符解析](https://www.postgresql.org/docs/17/typeconv-oper.html)
