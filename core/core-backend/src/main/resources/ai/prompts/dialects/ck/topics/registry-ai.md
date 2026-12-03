# 注册表 AI · AIFilter 至 aiSimilarity

> 在 ClickHouse 26.11 查 注册表 AI 的参数、写法或返回结果时读。

### AIFilter

`AIFilter(text, condition[, params])`

等价名称 aiFilter。起始版本 26.8.0。参数类型 text String；condition String；params Map(String, String)。返回 UInt8。

示例 `SELECT * FROM reviews WHERE aiFilter(body, 'the customer is angry about shipping')`

### AIRedact

`AIRedact(text, categories[, params])`

等价名称 aiRedact。起始版本 26.8.0。参数类型 text String；categories Array(String)；params Map(String, String)。返回 String。

示例 `SELECT aiRedact('Purchase was done by customer John Doe with email test@test.org', ['email', 'credit_card', 'name'])`

### AISimilarity

`AISimilarity(text1, text2, model[, params])`

等价名称 aiSimilarity。起始版本 26.8.0。参数类型 text1 String；text2 String；model const String；params Map(String, String)。返回 Nullable(Float32)。

示例 `SELECT aiSimilarity('cat', 'kitten', 'text-embedding-3-small', map('credentials', 'ai_embedding_credentials'))`

### aiFilter

`aiFilter(text, condition[, params])`

起始版本 26.8.0。参数类型 text String；condition String；params Map(String, String)。返回 UInt8。

示例 `SELECT * FROM reviews WHERE aiFilter(body, 'the customer is angry about shipping')`

### aiRedact

`aiRedact(text, categories[, params])`

起始版本 26.8.0。参数类型 text String；categories Array(String)；params Map(String, String)。返回 String。

示例 `SELECT aiRedact('Purchase was done by customer John Doe with email test@test.org', ['email', 'credit_card', 'name'])`

### aiSimilarity

`aiSimilarity(text1, text2, model[, params])`

起始版本 26.8.0。参数类型 text1 String；text2 String；model const String；params Map(String, String)。返回 Nullable(Float32)。

示例 `SELECT aiSimilarity('cat', 'kitten', 'text-embedding-3-small', map('credentials', 'ai_embedding_credentials'))`
