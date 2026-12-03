# 分组聚合、统计、连接文本与 JSON 汇总

> 统计笔数、去重人数、每组一行的合计、方差、按序拼接或聚合为 JSON 时读。

{{shared:mysql/counts}}

{{shared:mysql/aggregates}}

- 上述方差和标准差均返回 DOUBLE。`MIN([DISTINCT] x)` 和 `MAX([DISTINCT] x)` 返回与输入相同类型的值。ANY_VALUE 可抑制 ONLY_FULL_GROUP_BY 检查。
  `GROUPING(k[,k2,...])` 标记 WITH ROLLUP 生成的小计，多参数组装整数位掩码。
- 空组 BIT_AND 返回全 1 的中性值，BIT_OR 和 BIT_XOR 返回全 0。二进制串输入有类型、等长且不超过 511 字节的限制。
- JSON_ARRAYAGG 将 SQL NULL 转为 JSON null。JSON_OBJECTAGG 的键不可为 SQL NULL，遇重复键时最后一个值生效，需要确保输入确定性。
  8.0.14 起 JSON 聚合可以用作窗口。数值、位和 JSON 聚合用于窗口时省略 DISTINCT。
- `ST_Collect([DISTINCT] geom)` 为 8.0.24+ 的空间聚合，返回点、线、面多对象或集合。
