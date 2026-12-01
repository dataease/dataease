# 类型转换、条件与上下文（USER 至 USER）

> 转换类型、选择空值替代、比较行内多个值或取当前上下文，或查询 USER 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## USER

返回当前 SQL 执行上下文的身份文本。

形式：`USER`。

实测 `USER` → `随求值时刻、身份或会话而变`（VARCHAR）。
