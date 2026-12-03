# 窗口排名、累计、分位与前后行

> 求 ROW_NUMBER、并列排名、逐笔累计、移动合计、首尾或上一行，或区分分组与窗口时读。

MySQL 8.0 支持以下窗口查询。8.0.22 起，偏移为非 NULL 的非负整数字面量、参数或允许的变量，桶数为正整数。

{{shared:mysql/ranking}}

{{shared:mysql/window-functions}}

允许扩展命名窗口时可用 `OVER (w ...)`。`NTH_VALUE(amt,2) FROM FIRST RESPECT NULLS OVER w` 在首行得到 NULL。
位和统计聚合等也可作窗口，GROUP_CONCAT 不支持 OVER。8.0 不支持窗口嵌套、EXCLUDE 或 IGNORE NULLS。
