# tablefunc · 行列转换与层级展开

> 目标库启用了 tablefunc，需要行列转换与层级展开时读。

需要在本数据库启用 tablefunc 1.0，并可解析扩展所在模式。crosstab 和 connectby 读取传入的来源查询或表，来源必须为已授权的固定只读查询/表。crosstab 的结果列由调用方声明，一参形式通常按行键及类别排序，双参形式显式提供类别顺序。

例如 `SELECT * FROM crosstab('SELECT k,c,v FROM (VALUES (1,1,8),(1,2,10)) t(k,c,v) ORDER BY k,c') AS p(id int,a int,b int)`。结果为一行 (1,8,10)。

## connectby

固定来源表 demo_dept(id text,parent_id text,sort_key int)。从键 A 展开，深度 1 仅取根和直接子项，0 表示不限层。排序列控制兄弟顺序，启用时结果末列需声明整数序号。路径分隔符生成 path 列，省略时移除此列。

- `connectby(text, text, text, text, integer) → SETOF record`
- `connectby(text, text, text, text, integer, text) → SETOF record`
- `connectby(text, text, text, text, text, integer) → SETOF record`
- `connectby(text, text, text, text, text, integer, text) → SETOF record`

例如 `SELECT * FROM connectby('demo_dept','id','parent_id','sort_key','A',1,'/') AS d(id text,parent text,depth int,path text,seq int) ORDER BY seq`。若仅有根 A 和子项 B，得到 (A,NULL,0,A,1)、(B,A,1,A/B,2)。

## crosstab

两段 SQL 分别提供有序源行及固定类别顺序，返回类型由调用者声明。

- `crosstab(text) → SETOF record`
- `crosstab(text, integer) → SETOF record`
- `crosstab(text, text) → SETOF record`

例如 `SELECT * FROM crosstab('SELECT k,c,v FROM (VALUES (1,1,8),(1,3,10)) t(k,c,v) ORDER BY k,c','VALUES (1),(2),(3)') AS p(id int,a int,b int,c int)`。(1,8,NULL,10)。单参示例见页首，按输入顺序填充。旧的第二个 integer 参数会被忽略。

## crosstab2

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab2(text) → SETOF tablefunc_crosstab_2`

例如 `SELECT * FROM crosstab2('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`，得到一行 `(A,8,10)`。

## crosstab3

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab3(text) → SETOF tablefunc_crosstab_3`

例如 `SELECT * FROM crosstab3('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`，得到一行 `(A,8,10,NULL)`。

## crosstab4

按行键与类别透视。数字后缀版本提供预定义数量的 text 值列。

- `crosstab4(text) → SETOF tablefunc_crosstab_4`

例如 `SELECT * FROM crosstab4('SELECT k,c,v FROM (VALUES (''A''::text,1,''8''::text),(''A'',2,''10'')) t(k,c,v) ORDER BY k,c')`，得到一行 `(A,8,10,NULL,NULL)`。

## normal_rand

按给定均值及标准差生成指定行数的随机样本。

- `normal_rand(integer, float8, float8) → SETOF float8`

例如 `SELECT normal_rand(2,2.5::float8,2.5::float8) LIMIT 1`。生成两个均值为 2.5、标准差为 2.5 的随机样本，LIMIT 1 取其一。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/tablefunc.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/tablefunc)
