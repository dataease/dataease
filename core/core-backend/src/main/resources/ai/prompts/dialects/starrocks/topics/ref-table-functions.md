# table functions · generate_series

> 用 GENERATE_SERIES 生成整数序列、将一行展开为多行或检查空行与 NULL 的行为时读。

### generate_series

`GENERATE_SERIES(start, end [, step])`

StarRocks 3.1 起支持。起点、终点和步长应使用相同的 INT、BIGINT 或 LARGEINT 类型，返回同类型的一列多行。
步长默认为 1，负数递减，0 会报错。步长方向与终点相反时返回零行，方向一致时包括能到达的终值。

3.3 起也可全部使用命名参数，如 `generate_series(start=>3, end=>7, step=>2)`。命名参数不能与位置参数混用。版本未知时先确认表函数可用。

以下查询返回 1、2、3。常量参数在 FROM 中使用 TABLE 包装。

```sql
SELECT generate_series FROM TABLE(generate_series(1, 3))
ORDER BY generate_series
```

参数来自前表的列时，可将表函数放在该表后按输入行展开。
字面量 NULL 会报错，列值为 NULL 的输入行产生零行。它改变结果行数，属于数据集 SQL。
