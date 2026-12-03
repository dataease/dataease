# 构造、转换、验证和测量 JSON

> 生成 JSON 对象/数组，修改返回的文档，验证 JSON Schema 或估算存储大小时读。

{{shared:mysql/json-build}}

MySQL 已弃用 JSON_MERGE。以下 JSON Schema 函数要求 8.0.17 或更高版本。

{{shared:mysql/json-validation}}

- `JSON_STORAGE_FREE(json_col)` 返回部分更新释放的空间，字面量返回 0。
- `JSON_SCHEMA_VALIDATION_REPORT(schema,doc)` 返回含 valid 以及失败时位置、原因的 JSON 对象。
  `JSON_SCHEMA_VALID('{"type":"array"}','[2]')` 为 1。支持 JSON Schema Draft 4 的受限实现，
  不支持外部引用。非法 JSON/schema 可能报错。
