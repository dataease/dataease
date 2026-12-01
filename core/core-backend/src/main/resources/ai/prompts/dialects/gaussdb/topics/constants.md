# GaussDB 常量与会话身份

> 查询当前用户、数据库、模式，区分 NULL 和字符串时读。

CURRENT_CATALOG 取当前数据库，CURRENT_SCHEMA 取当前模式。CURRENT_USER、CURRENT_ROLE、USER 和 SESSION_USER 涉及当前或登录身份，角色切换后要核对查询所需的一项。LOCALTIMESTAMP 给出本地时间戳，SYSDATE 按兼容规则解释。NULL 表示没有值；用 IS NULL 检查。

```sql
SELECT CURRENT_CATALOG, CURRENT_SCHEMA, CURRENT_USER, SESSION_USER,
       CAST(NULL AS INTEGER) IS NULL AS missing
```

[常量与宏](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0354.html)
