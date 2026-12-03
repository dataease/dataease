# StarRocks 3.5 明细分析与去重结果

> 按组挑最后一单、并列排名、逐笔累计金额或区分排序键时读。

按日期找每组最后一单时，用 ROW_NUMBER 分区并在排序中增加唯一订单号。可以在外层筛选行号，StarRocks 3.5 也提供 QUALIFY。

{{shared:mysql/ranking}}
