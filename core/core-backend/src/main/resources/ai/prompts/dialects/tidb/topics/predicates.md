# 三值逻辑、比较、数值运算与条件表达式

> 筛除空值、选择默认值、处理零除、按照阈值分档或比较两个可能为空的字段时读。

比较 `=`、`<>`/ `!=`、`<`、`<=`、`>`、`>=` 遇 SQL NULL 通常返回 NULL。空值安全等号 `<=>` 可比较两个空值。`x IS [NOT] NULL`、`ISNULL(x)`、`IS [NOT] TRUE/FALSE/UNKNOWN` 返回 0/1。`[NOT] BETWEEN a AND b` 包含端点。IN/NOT IN 可取值列表或子查询；IN 列表含 NULL 且无匹配时结果是 NULL。ROW(a,b) 或 (a,b) 逐项比较，次序比较按字典序。

AND/&&、OR、XOR、NOT/! 按三值逻辑计算。|| 默认为 OR，PIPES_AS_CONCAT 下为串接。用括号固定混合逻辑、比较、按位和算术的求值次序。LIKE/ILIKE 用通配符，REGEXP/RLIKE 检查正则模式。SELECT 的等号比较两个值；用户变量赋值 := 会改变会话状态。

- `CASE WHEN p THEN a ... [ELSE b] END` 或 `CASE x WHEN v THEN a ... END` 返回首个命中分支，未命中时返回 ELSE 或 NULL。结果类型由候选返回值共同推导。`IF(test,yes,no)` 将 0 或 NULL 视为假。
- `COALESCE(x,...)` 取首个非空值，`IFNULL(x,fallback)` 为空时返回第二参；`NULLIF(x,y)` 相等则 NULL，否则取 x。`GREATEST(a,b,...)`、`LEAST(a,b,...)` 返回比较规则下最大、最小值，有 NULL 即 NULL。`INTERVAL(x,p1,p2,...)` 按已升序阈值返回不大于 x 的阈值数，NULL x 返回 -1。
- 整数或小数的 +、-、*、/ 和一元 +/-。DIV 截取整数商，% 或 MOD 取余数；SELECT 中除零结果 NULL，sql_mode 可影响警告。&、|、^、~、<<、>>、BIT_COUNT(n) 表示按位与、或、异或、反转、移位和置位计数。TiDB 的二进制字符串位运算与 MySQL 8 有差异，需要数值位图时显式转 UNSIGNED。

~~~sql
SELECT NULL <=> NULL, 2 NOT IN (1,NULL), IFNULL(9 / NULLIF(0,0),0),
       INTERVAL(10,3,10,20), BIT_COUNT(7), 7 DIV 3
~~~

依次为 1、NULL、0、2、3、2。对业务指标区分“无数据”与 0 后再决定是否应用 IFNULL。
