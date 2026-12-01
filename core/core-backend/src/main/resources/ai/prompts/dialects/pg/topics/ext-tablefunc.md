# tablefunc · 行列转换与层级展开

> 目标库启用了 tablefunc，需要行列转换与层级展开时读。

需要在本数据库启用 tablefunc 1.0，并可解析扩展所在模式。crosstab 和 connectby 读取传入的来源查询或表，来源必须为已授权的固定只读查询/表。crosstab 的结果列由调用方声明，一参形式通常按行键及类别排序，双参形式显式提供类别顺序。

例如 `SELECT * FROM crosstab('SELECT k,c,v FROM (VALUES (1,1,8),(1,2,10)) t(k,c,v) ORDER BY k,c') AS p(id int,a int,b int)`。结果为一行 (1,8,10)。

## connectby

按父键和子键递归展开关系。显式声明输出列结构与层级。

- `connectby(text, text, text, text, integer) → SETOF record`
- `connectby(text, text, text, text, integer, text) → SETOF record`
- `connectby(text, text, text, text, text, integer) → SETOF record`
- `connectby(text, text, text, text, text, integer, text) → SETOF record`

## crosstab

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab(text) → SETOF record`
- `crosstab(text, integer) → SETOF record`
- `crosstab(text, text) → SETOF record`

例如 `SELECT * FROM crosstab('SELECT k,c,v FROM (VALUES (1,1,8),(1,2,10)) t(k,c,v) ORDER BY k,c') AS p(id int,a int,b int)`。

## crosstab2

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab2(text) → SETOF tablefunc_crosstab_2`

例如 `SELECT * FROM crosstab2('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`。

## crosstab3

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab3(text) → SETOF tablefunc_crosstab_3`

例如 `SELECT * FROM crosstab3('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`。

## crosstab4

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab4(text) → SETOF tablefunc_crosstab_4`

例如 `SELECT * FROM crosstab4('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`。

## normal_rand

按给定均值及标准差生成指定行数的随机样本。

- `normal_rand(integer, float8, float8) → SETOF float8`

例如 `SELECT normal_rand(2,2.5::float8,2.5::float8) LIMIT 1`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/tablefunc.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/tablefunc)
