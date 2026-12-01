# GaussDB 账本摘要

> 检查账本表的摘要一致性时读。

例如在已有防篡改表的部署上，`ledger_hist_check('public','orders_ledger')` 检查历史记录，核对调用权限后读取布尔结果。

### ledger_gchain_check

- `ledger_gchain_check(text, text)` → Boolean。

### ledger_hist_check

- `ledger_hist_check(text, text)` → Boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 账本数据库的函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0376.html)
