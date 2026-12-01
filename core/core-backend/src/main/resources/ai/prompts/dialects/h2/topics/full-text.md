# 全文搜索、原生索引与 Lucene

> 需要按词查找已索引的授权行、读取相关性评分，或辨认 FT_SEARCH_DATA 与 FTL_SEARCH_DATA 时读。

H2 随包提供原生全文类。以下表函数须先由现场管理者对数据库初始化相应组件，为有主键的表建立索引，并授予读取权限。桌面默认连接本身不能证明索引已经存在。

## FT_SEARCH 与 FT_SEARCH_DATA

`FT_SEARCH(text, limit, offset)` 返回匹配行的 QUERY 和 SCORE，原生评分为 1.0。`FT_SEARCH_DATA(text, limit, offset)` 返回 SCHEMA、TABLE、COLUMNS、KEYS 和 SCORE，可按键回到授权业务表。limit=0 表示不限条数，offset 跳过前若干条。QUERY 是定位行的条件片段。

已为 NOTES(ID, BODY) 建立原生全文索引，ID=7 的 BODY 是 blue notebook 时，`SELECT KEYS, SCORE FROM FT_SEARCH_DATA('notebook',5,0)` 得到 `[7], 1.0`。同参数的 FT_SEARCH 返回指向该主键的查询片段和评分。

## FTL_SEARCH 与 FTL_SEARCH_DATA

`FTL_SEARCH(text, limit, offset)` 返回 QUERY 和 Lucene 相关性 SCORE。`FTL_SEARCH_DATA(text, limit, offset)` 返回模式、表、键列、键值与评分。表达式随 Lucene 的查询解析器，示例 `SELECT KEYS, SCORE FROM FTL_SEARCH_DATA('notebook',5,0)`。需要额外的兼容 Lucene 依赖、已配置的索引与分词规则。分数由现场语料决定。
