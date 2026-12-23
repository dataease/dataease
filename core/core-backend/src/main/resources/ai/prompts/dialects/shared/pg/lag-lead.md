LAG 取同一分区中较早行的值，LEAD 取较晚行的值，先后由窗口排序决定，默认偏移 1 行。用稳定的排序键确定行顺序。越界时返回第三个参数，省略时返回 SQL NULL。
例如 `LAG(id, 1, 0) OVER (ORDER BY id)` 取前一个编号，第一行返回 0。`LAG(amount, 1, 0) OVER (ORDER BY order_id)` 改取前一笔金额。按普通 PG 语义，若前一行存在但金额为 NULL，结果仍为 NULL。
