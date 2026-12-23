# Oracle 19c 相关性、线性回归、t 检验与 LOB 转换

> 查 REGR、STATS_T_TEST、字符集转换或空 LOB 的具体重载时读。

### REGR_SLOPE

`REGR_SLOPE(y, x)`

对配对数值求回归斜率。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_INTERCEPT

`REGR_INTERCEPT(y, x)`

对配对数值求截距。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_COUNT

`REGR_COUNT(y, x)`

对配对数值求两个输入均非空的行数。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_R2

`REGR_R2(y, x)`

对配对数值求决定系数。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_AVGX

`REGR_AVGX(y, x)`

对配对数值求自变量平均值。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_AVGY

`REGR_AVGY(y, x)`

对配对数值求因变量平均值。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_SXX

`REGR_SXX(y, x)`

对配对数值求自变量离差平方和。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_SYY

`REGR_SYY(y, x)`

对配对数值求因变量离差平方和。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### REGR_SXY

`REGR_SXY(y, x)`

对配对数值求交叉离差乘积和。窗口形式追加 OVER (...)，任一值为空的配对跳过。

### STATS_T_TEST_ONE

`{ STATS_T_TEST_ONE ( expr1 [, expr2 ] | { { STATS_T_TEST_PAIRED | STATS_T_TEST_INDEP | STATS_T_TEST_INDEPU } ( expr1, expr2 } } [, { { 'STATISTIC' | 'ONE_SIDED_SIG' } , expr3 | 'TWO_SIDED_SIG' | 'DF' } ] )`

分别面向单样本、配对样本、独立同方差或独立异方差样本。结果种类取决于传入的返回值选择参数。

### STATS_T_TEST_PAIRED

`{ STATS_T_TEST_ONE ( expr1 [, expr2 ] | { { STATS_T_TEST_PAIRED | STATS_T_TEST_INDEP | STATS_T_TEST_INDEPU } ( expr1, expr2 } } [, { { 'STATISTIC' | 'ONE_SIDED_SIG' } , expr3 | 'TWO_SIDED_SIG' | 'DF' } ] )`

分别面向单样本、配对样本、独立同方差或独立异方差样本。结果种类取决于传入的返回值选择参数。

### STATS_T_TEST_INDEP

`{ STATS_T_TEST_ONE ( expr1 [, expr2 ] | { { STATS_T_TEST_PAIRED | STATS_T_TEST_INDEP | STATS_T_TEST_INDEPU } ( expr1, expr2 } } [, { { 'STATISTIC' | 'ONE_SIDED_SIG' } , expr3 | 'TWO_SIDED_SIG' | 'DF' } ] )`

分别面向单样本、配对样本、独立同方差或独立异方差样本。结果种类取决于传入的返回值选择参数。

### STATS_T_TEST_INDEPU

`{ STATS_T_TEST_ONE ( expr1 [, expr2 ] | { { STATS_T_TEST_PAIRED | STATS_T_TEST_INDEP | STATS_T_TEST_INDEPU } ( expr1, expr2 } } [, { { 'STATISTIC' | 'ONE_SIDED_SIG' } , expr3 | 'TWO_SIDED_SIG' | 'DF' } ] )`

分别面向单样本、配对样本、独立同方差或独立异方差样本。结果种类取决于传入的返回值选择参数。

### CORR_S

`{ CORR_K | CORR_S } (expr1, expr2 [, { COEFFICIENT | ONE_SIDED_SIG | ONE_SIDED_SIG_POS | ONE_SIDED_SIG_NEG | TWO_SIDED_SIG } ] )`

分别计算 Spearman 或 Kendall 秩相关。可选参数选择返回相关系数或显著性。

### CORR_K

`{ CORR_K | CORR_S } (expr1, expr2 [, { COEFFICIENT | ONE_SIDED_SIG | ONE_SIDED_SIG_POS | ONE_SIDED_SIG_NEG | TWO_SIDED_SIG } ] )`

分别计算 Spearman 或 Kendall 秩相关。可选参数选择返回相关系数或显著性。

### TRANSLATE USING

`TRANSLATE ( char USING { CHAR_CS | NCHAR_CS } )`

CHAR_CS 使用数据库字符集，NCHAR_CS 使用国家字符集。

### EMPTY_BLOB / EMPTY_CLOB

`{ EMPTY_BLOB | EMPTY_CLOB }( )`

返回已初始化的空 LOB 定位器。空 LOB 与 SQL NULL 的含义不同。

### TO_CLOB (BLOB)

`TO_CLOB( { bfile | blob } [, csid] [, mime_type] )`

查询已存储的 BLOB 时，根据实际源字符集转换为 CLOB。外部文件输入需单独授权。

### TO_CHAR (BLOB)

`TO_CHAR( { bfile | blob } [, csid] )`

二进制 LOB 转字符值时需确认源编码和结果大小。此处仅使用库内 LOB。
