# 类型转换与范围构造 · xml

> 给未知字面量选定 SQL 类型及区间边界时读。

优先使用 CAST(expr AS type) 或 expr::type 说明转换意图。多参的类型实现也供 PostgreSQL 执行精度/长度约束。范围构造接受可选边界符，多范围可接受同族范围。

## xml

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `xml(text) → xml`

例如 `SELECT pg_catalog.xml('Q2'::text)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/datatype.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
