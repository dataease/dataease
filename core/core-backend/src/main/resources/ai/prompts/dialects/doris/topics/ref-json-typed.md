# JSON 按路径取类型化值与容错解析

> 在 Apache Doris 3.x 查询 json functions 的参数、写法或返回值时读。

### JSON_EXTRACT_BIGINT

`JSON_EXTRACT_BIGINT(document, path)`

按 JSON 路径读取字段，返回 BIGINT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_BIGINT('{"qty":3}', '$.qty')`

### JSON_EXTRACT_BOOL

`JSON_EXTRACT_BOOL(document, path)`

按 JSON 路径读取字段，返回 BOOLEAN 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_BOOL('{"ok":true}', '$.ok')`

### JSON_EXTRACT_DOUBLE

`JSON_EXTRACT_DOUBLE(document, path)`

按 JSON 路径读取字段，返回 DOUBLE 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_DOUBLE('{"qty":3}', '$.qty')`

### JSON_EXTRACT_INT

`JSON_EXTRACT_INT(document, path)`

按 JSON 路径读取字段，返回 INT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_INT('{"qty":3}', '$.qty')`

### JSON_EXTRACT_ISNULL

`JSON_EXTRACT_ISNULL(document, path)`

返回路径值是否为 JSON null 的布尔值。

示例 `SELECT JSON_EXTRACT_ISNULL('{"qty":3}', '$.qty')`

### JSON_EXTRACT_LARGEINT

`JSON_EXTRACT_LARGEINT(document, path)`

按 JSON 路径读取字段，返回 LARGEINT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_LARGEINT('{"qty":3}', '$.qty')`

### JSON_EXTRACT_NO_QUOTES

`JSON_EXTRACT_NO_QUOTES(value, path [, path ...])`

3.0.6 起支持。提取字符串时去掉 JSON 的外围双引号。

示例 `SELECT JSON_EXTRACT_NO_QUOTES('{"city":"Xi An"}', '$.city')`

### JSON_EXTRACT_STRING

`JSON_EXTRACT_STRING(document, path)`

按 JSON 路径读取字段，返回 STRING 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSON_EXTRACT_STRING('{"name":"Doris"}', '$.name')`

### JSON_PARSE_ERROR_TO_INVALID

`JSON_PARSE_ERROR_TO_INVALID(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSON_PARSE_ERROR_TO_INVALID('{}')`

### JSON_PARSE_ERROR_TO_NULL

`JSON_PARSE_ERROR_TO_NULL(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSON_PARSE_ERROR_TO_NULL('{}')`

### JSON_PARSE_ERROR_TO_VALUE

`JSON_PARSE_ERROR_TO_VALUE(json_text, default_json_text)`

解析为 JSON，非法输入时使用第二个参数提供的合法 JSON。

示例 `SELECT JSON_PARSE_ERROR_TO_VALUE('{}', '{}')`

### JSON_PARSE_NOTNULL

`JSON_PARSE_NOTNULL(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSON_PARSE_NOTNULL('{}')`

### JSONB_EXTRACT

`JSONB_EXTRACT(value, path [, path ...])`

JSON_EXTRACT 的别名，用路径读取 JSON 值。

示例 `SELECT JSONB_EXTRACT('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_BIGINT

`JSONB_EXTRACT_BIGINT(document, path)`

按 JSON 路径读取字段，返回 BIGINT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_BIGINT('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_BOOL

`JSONB_EXTRACT_BOOL(document, path)`

按 JSON 路径读取字段，返回 BOOLEAN 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_BOOL('{"ok":true}', '$.ok')`

### JSONB_EXTRACT_DOUBLE

`JSONB_EXTRACT_DOUBLE(document, path)`

按 JSON 路径读取字段，返回 DOUBLE 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_DOUBLE('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_INT

`JSONB_EXTRACT_INT(document, path)`

按 JSON 路径读取字段，返回 INT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_INT('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_ISNULL

`JSONB_EXTRACT_ISNULL(document, path)`

返回路径值是否为 JSON null 的布尔值。

示例 `SELECT JSONB_EXTRACT_ISNULL('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_LARGEINT

`JSONB_EXTRACT_LARGEINT(document, path)`

按 JSON 路径读取字段，返回 LARGEINT 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_LARGEINT('{"qty":3}', '$.qty')`

### JSONB_EXTRACT_STRING

`JSONB_EXTRACT_STRING(document, path)`

按 JSON 路径读取字段，返回 STRING 类型；路径未命中或类型不匹配时返回 SQL NULL。

示例 `SELECT JSONB_EXTRACT_STRING('{"name":"Doris"}', '$.name')`

### JSONB_PARSE

`JSONB_PARSE(json_text)`

JSON_PARSE 的别名，返回解析后的 JSON。

示例 `SELECT JSONB_PARSE('{}')`

### JSONB_PARSE_ERROR_TO_INVALID

`JSONB_PARSE_ERROR_TO_INVALID(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSONB_PARSE_ERROR_TO_INVALID('{}')`

### JSONB_PARSE_ERROR_TO_NULL

`JSONB_PARSE_ERROR_TO_NULL(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSONB_PARSE_ERROR_TO_NULL('{}')`

### JSONB_PARSE_ERROR_TO_VALUE

`JSONB_PARSE_ERROR_TO_VALUE(json_text, default_json_text)`

解析为 JSON，非法输入时使用第二个参数提供的合法 JSON。

示例 `SELECT JSONB_PARSE_ERROR_TO_VALUE('{}', '{}')`

### JSONB_PARSE_NOTNULL

`JSONB_PARSE_NOTNULL(json_text)`

把文本解析为 JSON，此版本手册列出的非法文本处理结果为 NULL。

示例 `SELECT JSONB_PARSE_NOTNULL('{}')`
