# 三值逻辑、比较、数值运算与条件表达式

> 筛除空值、空值补零、处理零除、按照阈值分档或比较两个可能为空的字段时读。

{{shared:mysql/conditions}}

{{shared:mysql/comparisons}}

LIKE/ILIKE 用通配符，REGEXP/RLIKE 检查正则模式。TiDB 的二进制字符串位运算与 MySQL 8 有差异，需要数值位图时显式转 UNSIGNED。
