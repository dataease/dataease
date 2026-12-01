# 布尔逻辑

> 处理真假与未知值时读。

三值逻辑。false AND NULL 为 false，true OR NULL 为 true，NOT NULL 仍为 NULL。WHERE 只留下真值。

## and / or / not

- `boolean AND boolean
  boolean OR boolean
  NOT boolean → boolean`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-logical.html)
