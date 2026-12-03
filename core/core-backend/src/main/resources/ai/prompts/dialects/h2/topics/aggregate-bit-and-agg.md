# 分组统计与位聚合 · BIT_AND_AGG 至 BIT_XNOR_AGG

> 将多行状态标记做位运算聚合时读。BIT_AND_AGG、BIT_OR_AGG、BIT_XOR_AGG、BIT_NAND_AGG、BIT_NOR_AGG、BIT_XNOR_AGG。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## BIT_AND_AGG

`{{BIT_AND_AGG}|{BIT_AND}}(expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位相与。

示例 `SELECT BIT_AND_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`0`。

## BIT_OR_AGG

`{{BIT_OR_AGG}|{BIT_OR}}(expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位相或。

示例 `SELECT BIT_OR_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`3`。

## BIT_XOR_AGG

`BIT_XOR_AGG( [ DISTINCT|ALL ] expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位异或。

示例 `SELECT BIT_XOR_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`0`。

## BIT_NAND_AGG

`BIT_NAND_AGG(expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位相与后取反。

示例 `SELECT BIT_NAND_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`-1`。

## BIT_NOR_AGG

`BIT_NOR_AGG(expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位相或后取反。

示例 `SELECT BIT_NOR_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`-4`。

## BIT_XNOR_AGG

`BIT_XNOR_AGG( [ DISTINCT|ALL ] expression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

对组中非空整数或二进制串逐位异或后取反。

示例 `SELECT BIT_XNOR_AGG(x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`-1`。
