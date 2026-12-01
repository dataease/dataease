# Calcite 窗口、行模式与流式表函数

> 求累计值和前后行，使用分区窗口、行模式识别、会话或滑动时间窗时读。

`agg(x) OVER (PARTITION BY k ORDER BY t ROWS BETWEEN UNBOUNDED PRECEDING AND
CURRENT ROW)` 对同键行按顺序累计，并保留每条输入。ROWS 按物理行计数；RANGE 按排序值处理同位行。LAST_VALUE 按当前帧取末行。
要读整组最后一项，显式将帧结束位置设为 UNBOUNDED FOLLOWING。命名窗口可在 WINDOW 子句定义后被多个表达式复用。

```sql
SELECT id, SUM(amount) OVER
  (ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS total
FROM (VALUES (1,10),(2,20),(3,5),(4,7)) AS t(id,amount)
ORDER BY id
```

累计列依次为 10、30、35、42。按排名筛选时，先在派生表投影 ROW_NUMBER，再在外层 WHERE 过滤其结果。

MATCH_RECOGNIZE 的语法与当前实现限制见行列转换与模式识别专题。它按分区与排序寻找行序列。PATTERN 描述模式变量，DEFINE
为变量定义条件，MEASURES 输出计算列；AFTER MATCH SKIP 决定下一次搜索起点。CLASSIFIER() 取模式变量，
MATCH_NUMBER() 取匹配序号，PREV、NEXT、FIRST、LAST 在匹配上下文读相邻或首末行。

TUMBLE、HOP、SESSION 表函数使用 TABLE 输入和 DESCRIPTOR 时间列。TUMBLE 的窗彼此不交叠；HOP
接收滑动间隔及窗口长度；SESSION 按空闲间距划分。以下只读表函数在宿主常量表上实测，得到 14:00（含）至 15:00（不含）的窗口，输入事件列保留。

```sql
WITH events(k,ts) AS (VALUES (1,TIMESTAMP '2024-01-12 14:30:01'))
SELECT * FROM TABLE(
  TUMBLE(TABLE events, DESCRIPTOR(ts), INTERVAL '1' HOUR))
```

HOP 的三个必需参数在表输入后依次是时间列描述、滑动步长、窗口长度；步长为一小时且窗长两小时时，这条事件进入两个窗口。SESSION 可在时间列描述后传
DESCRIPTOR(k) 和空闲间隔，对同键事件分会话。普通维表、流输入及可下推调用的能力各异。WINDOW_START、WINDOW_END
属于表函数输出时要引用真实列；分组辅助函数 TUMBLE_START、HOP_END 等需要对应的分组调用。

依据为
[Calcite 1.35.0 窗口及表函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#window-functions)
。宿主 1.35.40-de，检索日期 2026-12-01。
