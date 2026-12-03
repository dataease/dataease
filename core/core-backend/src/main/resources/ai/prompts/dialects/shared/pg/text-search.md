显式指定相同的文本搜索配置来固定分词行为。to_tsvector 生成带位置信息的词元向量。
例如 `to_tsvector('simple','green blue') @@ to_tsquery('simple','blue')` 为真。
也可直接从普通文本构造查询。`to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen')` 和 `to_tsvector('simple','red pen') @@ plainto_tsquery('simple','pen red')` 均为 true，改查 blue 为 false。NULL 文档的向量为 NULL，WHERE 会滤掉这一行。
