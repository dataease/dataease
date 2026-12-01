# 筛选谓词、空值三值逻辑与区间重叠

> 需要比较可空列、做存在性筛选、区分模糊匹配与正则、检查重叠区间或数组下标时读。

### 比较、BETWEEN、IN、EXISTS、ALL 与 ANY

WHERE 只保留 TRUE。普通比较遇到 NULL 变成 UNKNOWN；IS [NOT] NULL 判断空值。IS [NOT] DISTINCT FROM 比较时将两个 NULL 看成相同。布尔列可以直接作为条件，也可用 IS TRUE、IS FALSE 或 IS UNKNOWN 明确三值语义。AND、OR 与 NOT 组合搜索条件时用括号表达优先级。

BETWEEN low AND high 包含两端。IN (v1,v2) 或 IN (subquery) 检查集合成员；NOT IN 的右侧若含 NULL 可能使结果为 UNKNOWN。要保留没有匹配订单的客户可写 `WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id=c.id)`。量化比较如 `price > ALL (SELECT limit_value FROM limits)`，ANY 与 SOME 表示至少一个满足。

### LIKE、REGEXP_LIKE、OVERLAPS、ARRAY_EXISTS

LIKE 的 % 匹配任意长度，_ 匹配一个字符；`label LIKE 'A!_%' ESCAPE '!'` 查找以 A_ 开头的文本。REGEXP_LIKE 的标志与位置见正则专题。`(start1,end1) OVERLAPS (start2,end2)` 判断日期时间段相交；恰好首尾相接的非零长度时段不会相交。

ARRAY_EXISTS(a,i) 判断数组中有无索引 i，不检查该索引上的值；空输入返回 FALSE。已声明的结构类型可用 IS OF (typename) 或 IS OF (ONLY typename) 测试动态类型；XML 文档用 IS VALIDATED 判断校验状态，XMLEXISTS 和 JSON_EXISTS 依各自路径语义判断是否存在。触发器事件和游标位置谓词仅在相应程序上下文有意义。
