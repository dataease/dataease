# GaussDB 全文检索

> 分词、向量匹配、相关性与命中排序时读。

例如 `to_tsvector('simple','green blue')` 生成带位置信息的词条向量，可与同一配置的查询词配对。

### get_current_ts_config

- `get_current_ts_config()` → regconfig。

### length

- `length(tsvector)` → integer。

### numnode

- `numnode(tsquery)` → integer。计算查询树的节点数。

### plainto_tsquery

- `plainto_tsquery([ config regconfig , ] query text)` → tsquery。根据搜索配置创建查询词条；普通用户输入可用 plainto_tsquery。

### querytree

- `querytree(query tsquery)` → text。

### setweight

- `setweight(tsvector, "char")` → tsvector。为向量中的匹配位置设置相关性权重。

### strip

- `strip(tsvector)` → tsvector。从词条向量移除位置和权重信息。

### to_tsquery

- `to_tsquery([ config regconfig , ] query text)` → tsquery。根据搜索配置创建查询词条；普通用户输入可用 plainto_tsquery。

### to_tsvector

- `to_tsvector([ config regconfig , ] document text)` → tsvector。根据文本搜索配置将原文规范化为词条向量。

### to_tsvector_for_batch

- `to_tsvector_for_batch([ config regconfig , ] document text)` → tsvector。

### ts_headline

- `ts_headline([ config regconfig, ] document text, query tsquery [, options text ])` → text。依据查询条件生成带命中信息的原文片段。

### ts_rank

- `ts_rank([ weights float4[], ] vector tsvector, query tsquery [, normalization integer ])` → float4。基于词条命中情况或覆盖密度计算相关性得分。

### ts_rank_cd

- `ts_rank_cd([ weights float4[], ] vector tsvector, query tsquery [, normalization integer ])` → float4。基于词条命中情况或覆盖密度计算相关性得分。

### ts_rewrite

- `ts_rewrite(query tsquery, target tsquery, substitute tsquery)` → tsquery。
- `ts_rewrite(query tsquery, select text)` → tsquery。

[华为云 GaussDB 集中式 V2.0-8.x · 文本检索函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2029.html)
