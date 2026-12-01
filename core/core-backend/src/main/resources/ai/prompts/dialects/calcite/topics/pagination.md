# Calcite 排序、分页与并列排名

> 取前 N 行、稳定分页、跳过若干行、按分组排名或区分 ROW_NUMBER 与 RANK 时读。

`ORDER BY key [ASC | DESC] [NULLS FIRST | NULLS LAST]` 决定外层结果的顺序。选择唯一列或追加唯一键后，
才能在相同输入上划出稳定的页。宿主的缺省空值排序为 LAST，业务依赖空值位置时显式写出。

页号从 1 开始时，偏移量为 `(页号 - 1) * 每页行数`。用 `OFFSET n ROWS FETCH NEXT k ROWS ONLY`。也可写
`LIMIT k OFFSET n` 或只用 `FETCH FIRST k ROWS ONLY`。本配置拒绝 `LIMIT start, count`。
从仅需部分行的内层结果再取分页时，将对应排序放在截取行的同一层。

```sql
SELECT id, ROW_NUMBER() OVER (ORDER BY id) AS n
FROM (VALUES (4), (1), (2), (3)) AS orders(id)
ORDER BY id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY
```

本机 DataEase Calcite 1.35.40-de 返回两行 `(3,3)`、`(4,4)`。窗口的 ORDER BY 确定编号，外层 ORDER
BY 确定页面顺序。RANK 对并列值给相同名次，DENSE_RANK 的下一名连续。仅按日期排名时附加订单号会打破原有并列，应按问题选择。

在 DataEase 跨源 SQL 编辑器用合成数据核对分页时，可直接使用上例的 VALUES 派生表。
当前跨源预览会给来源表补模式名；多个省略 FROM 的 SELECT 常量分支经 UNION ALL 组合，
即使通过 Calcite JDBC，也可能在此步失败。实际表可以直接用作 FROM 来源。

依据为
[Apache Calcite 1.35.0 SQL 语法](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#grammar)
和 DataEase 1.35.40-de 默认解析器。检索日期 2026-12-01。
