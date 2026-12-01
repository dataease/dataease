# GaussDB 定长字符扩展

> 了解 bpchar 的比较与模式匹配时读。

定长字符直接比较 LIKE 时需核对扩展和兼容选项。表达式示例为 `bpcharlikebpchar('A1'::bpchar, 'A%'::bpchar)`。

### bpcharlikebpchar

- `bpcharlikebpchar(BPCHAR, BPCHAR)` → BOOL。关联设置 SQL_COMPATIBILITY, behavior_compat_options。比较选项 enable_bpcharlikebpchar_compare。

### bpcharnlikebpchar

- `bpcharnlikebpchar(BPCHAR, BPCHAR)` → BOOL。关联设置 SQL_COMPATIBILITY, behavior_compat_options。比较选项 enable_bpcharlikebpchar_compare。

[华为云 GaussDB 集中式 V2.0-8.x · 扩展函数和操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1839.html)
