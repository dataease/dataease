# 排名、环比、分桶、移动窗口与累计额

> 保留明细行后做并列排名、逐笔累计金额、比较相邻行或计算分组中首末值时读。

TiDB 8.5 的窗口需要 tidb_enable_window_function 开启。

{{shared:mysql/ranking}}

{{shared:mysql/window-functions}}

8.5.8 的执行计划检查会拒绝 IGNORE NULLS、FROM LAST、GROUPS 帧和 DISTINCT 窗口。
