SQL 编辑器可以用 PostgreSQL 的 XMLTABLE 把匹配的节点展开为带类型列的行集。
每个 v 产生一行，此例依次得到整数 1、2。计算字段的单行公式不能直接绑定这个行集，可先在数据集 SQL 中生成 qty 列。

```sql
SELECT t.qty
FROM XMLTABLE('/r/v'
  PASSING XMLPARSE(DOCUMENT '<r><v>1</v><v>2</v></r>')
  COLUMNS qty integer PATH '.') AS t
ORDER BY t.qty
```
