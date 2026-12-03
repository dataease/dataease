# 内置函数 · LOG10 至 REGEXP_MATCH

> 查字节长度、子串位置、正则计数、正则首个匹配，或 LOG10 至 REGEXP_MATCH 的重载时读。

### LOG10

`log10({numeric|double})`

示例 `SELECT log10(100)`

### LOWER

`lower(string)`

返回字符串。

示例 `SELECT LOWER('MR. SCOTT MCMILLAN') "Lowercase" FROM DUAL`

### LOWER_INC

`lower_inc(anyrange)`

示例 `SELECT LOWER_INC( NUMRANGE(1.1, 2.2) ) "“Result" FROM DUAL`

### LOWER_INF

`lower_inf(anyrange)`

示例 `SELECT LOWER_INF( '(,)'::DATERANGE ) "Result" FROM DUAL`

### LPAD

`lpad(string text,length int [, fill text])`

返回字符串。

示例 `SELECT LPAD('Page 1',15,'*.') "LPAD example" FROM DUAL`

### LSEG

`lseg(box) lseg(point, point)`

示例 `SELECT lseg(box'((0,0),(0,1))') FROM dual`

### LTRIM

`ltrim(string text [, characters text])`

返回VARCHAR。

示例 `SELECT LTRIM('<=====>BROWNING<=====>', '<>=') "LTRIM Example" FROM DUAL`

### MAKE_DATE

`make_date(year int, month int, day int)`

返回date。

示例 `SELECT make_date(2013, 7, 15)`

### MAKE_INTERVAL

`make_interval(years int default 0, months int default 0, weeks int default 0, days int default 0, hours int default 0, mins int default 0, secs double default 0.0)`

返回interval。

示例 `SELECT make_interval(years := 3, months := 7)`

### MAKE_TIME

`make_time(hour int, min int, sec double)`

示例 `SELECT make_time(23, 59, 5.9)`

### MAKE_TIMESTAMP

`make_timestamp(year int, month int, day int, hour int, min int, sec double)`

返回timestamp。

示例 `SELECT make_timestamp(2014,12,28,6,30,45.887)`

### MAKE_TIMESTAMPTZ

`make_timestamptz(year int, month int, day int, hour int, min int, sec double[, timezone text])`

返回timestamp。

示例 `SELECT make_timestamptz(1973, 07, 15, 08, 15, 55.33, '+8')`

### MAX

`max(expression)`

示例 `SELECT MAX(salary) "Maximum" FROM employees`

### MD5

`md5(string)`

示例 `SELECT md5('Th\000omas '::bytea)`

### MIN

`min(expression)`

示例 `SELECT MIN(hire_date) "Earliest" FROM employees`

### MOD

`mod(y,x)`

示例 `SELECT MOD(11,4) "Modulus" FROM DUAL`

### MODE

`mode() WITHIN GROUP (ORDER BY expr [ DESC | ASC | USING operator ] ) [ FILTER ( WHERE filter_clause ) ] OVER ( [ query_partition_clause ] )`

`query_partition_clause： PARTITION BY expr [ , … ] 或PARTITION BY ( expr [ , … ] )`

### MONTHS_BETWEEN

`months_between(date date1, date date2)`

返回double。

示例 `SELECT months_between ('2007-02-28 111111', '2007-04-30 112121')`

### NANVL

`nanvl(numeric n1, numeric n2)`

示例 `SELECT nanvl(1, 45.4)`

### NEW_TIME

`new_time(str timestamp, zonename1 text, zonename2 text)`

示例 `SELECT new_time('2022-10-24 21:30:00', 'GMT', 'PRC')`

### NEXT_DAY

`next_day(date1 date, weekday text)`

返回date。

示例 `SELECT next_day ('2003-08-01 111211', 'TUESDAY')`

### NLSSORT

`nlssort(expr,nls_param)`

返回字符。

### NOW

`now()`

返回timestamp。

示例 `SELECT now()`

### NTH_VALUE

`nth_value(value any, nth integer) over ([PARTITION BY partition_expression] [ORDER BY sort_expression [ASC|DESC]])`

### NULLIF

`nullif(expr1, expr2)`

### NUMTODSINTERVAL

`NUMTODSINTERVAL(n, 'interval_unit')`

示例 `SELECT numtodsinterval(27 , 'hour') FROM dual`

### NUMTOYMINTERVAL

`NUMTOYMINTERVAL(n, 'interval_unit')`

示例 `SELECT numtoyminterval(27 , 'month') FROM dual`

### NVL

`nvl(expr1, expr2)`

### NVL2

`nvl2(expr1,expr2,expr3)`

### OCTET_LENGTH

`octet_length(string)`

UTF-8 下，`SELECT CHAR_LENGTH('沪A'), OCTET_LENGTH('沪A')` 分别得 2 个字符和 4 个字节。
两个函数的 NULL 文本输入均返回 NULL。

### ORA_HASH

`ORA_HASH(expr [, max_bucket[,seed_value]])`

示例 `SELECT ORA_HASH('KingbaseES', 99, 5)`

### OVERLAY

`overlay(string placing string FROM int [for int])`

示例 `SELECT OVERLAY('1234567890' PLACING 'hom' FROM 2 FOR 4)`

### PI

`pi()`

返回double。

示例 `SELECT pi()`

### POSITION

`position(substring in string)`

示例 `SELECT position('\000om'::bytea in 'Th\000omas'::bytea)`

### POWER

`power(a dp, b dp)`

`power(a numeric, b numeric)`

示例 `SELECT power(8, 3.0)`

### QUOTE_IDENT

`quote_ident(string text)`

示例 `SELECT quote_ident('Foo bar')`

### QUOTE_LITERAL

`quote_literal(string text)`

示例 `SELECT quote_literal(E'O’Reilly')`

### QUOTE_NULLABLE

`quote_nullable(string text) quote_nullable(value anyelement)`

示例 `SELECT quote_nullable(NULL)`

### RADIANS

`radians(dp)`

示例 `SELECT radians(45.0)`

### RADIUS

`radius(circle)`

示例 `SELECT radius(circle'((0,0),2.0)')`

### RAND

`rand([seed int])`

示例 `SELECT rand()`

### RANDOM

`random()`

示例 `SELECT random()`

### RANGE_MERGE

`range_merge(anyrange,anyrange)`

示例 `SELECT range_merge('[1,2)'::int4range,'[3,4)'::int4range)`

### RATIO_TO_REPORT

`ratio_to_report ( expr ) over ( query_partion_clause )`

返回numeric。

示例 `SELECT name, score, ratio_to_report(score) over(PARTITION BY name) FROM t1 ORDER BY name`

### RAWTOHEX

`rawtohex(raw)`

示例 `SELECT rawtohex(raw '1112') FROM dual`

### RAWTONHEX

`rawtonhex(raw)`

示例 `SELECT rawtonhex('1') FROM dual`

### REGEXP_COUNT

`regexp_count(source_char,pattern [,position [,match_param]])`

示例 `SELECT regexp_count('abc123', '[a-z]'), regexp_count('a1b2c3', '[a-z]') FROM dual`

### REGEXP_INSTR

`regexp_instr(source_char,pattern [,position [,occurrence [,return_option [,match_param [,subexpr]]]]])`

示例 `SELECT regexp_instr('foobarbaquebaz','b', 1,2,9,'i')`

### REGEXP_LIKE

`regexp_like( source, pattern [,match_param])`

示例 `SELECT regexp_like('Steven', '^Ste(v|ph)en$')`

### REGEXP_MATCH

`regexp_match( source, pattern [,match_param])`

示例 `SELECT regexp_match('foobarbequebaz','ba.', 'i')`
