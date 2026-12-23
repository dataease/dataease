- `JSON_DEPTH(d)` 返回最大嵌套层数，`JSON_LENGTH(d[,path])` 返回所选对象成员数或数组元素数（标量为 1）。
  `JSON_TYPE(j)` 返回 'OBJECT'、'ARRAY' 等类型名。`JSON_VALID(v)` 判断文本是否是合法 JSON，
  `JSON_VALID('x')` 为 0。`JSON_PRETTY(d)` 返回缩进格式的字符串。`JSON_STORAGE_SIZE(d)` 为二进制
  JSON 所需字节。
- `JSON_SCHEMA_VALID(schema,doc)` 按支持的关键字校验文档，返回 1 或 0。无效的 schema 可能报错。
  简单的结构约束可用 `SELECT JSON_SCHEMA_VALID('{"type":"array","minItems":2}', '[1]')`，结果为 0。
