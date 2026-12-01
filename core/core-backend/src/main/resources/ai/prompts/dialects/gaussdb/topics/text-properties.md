# GaussDB TEXTLEN 与 PG_COLLATION_FOR

> 核对文本字段的逻辑长度或分组、排序所用的字符序时读。

### textlen

`textlen(text)` 返回 int，表示 text 的逻辑长度。按字符计数还可写 `character_length(string)`。查询字节长度时选 `octet_length`。

### pg_collation_for

`pg_collation_for(any)` 返回 text。输入常量要先显式转换。也可用 SQL 表达式 `COLLATION FOR (expr)`。有字符序的输入返回字符序名，未指定时可能得到 NULL；不能排序的类型会报错。

```sql
SELECT textlen('north'::text) AS label_length,
       pg_collation_for('north'::text) AS label_collation
```

预期 label_length 为 5，字符序名由目标库决定。

[其它函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0394.html) · [系统表信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2054.html) · [字符处理函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html)
