# JSON 路径、成员、键值、校验与存储空间

> 取 JSON 字段、判断数组成员、查找路径、区分缺键与 JSON null 或校验文档结构时读。

{{shared:mysql/json-path}}

{{shared:mysql/json-validation}}

TiDB 8.5 的 JSON_SCHEMA_VALID 遇到无效 schema 会报错。此版本缺少 JSON_SCHEMA_VALIDATION_REPORT，验证失败原因应结合业务 schema 核对。TiKV 压缩后的物理大小另计。JSON_STORAGE_FREE(doc) 对合法值恒为 0。JSON_VALUE 和表值 JSON_TABLE 在此基线未实现。
