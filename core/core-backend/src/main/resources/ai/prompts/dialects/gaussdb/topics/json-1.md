# GaussDB JSON 与 JSONB（array_to_json 至 json_quote）

> 解析嵌套属性、展开数组、构造对象和转为关系行时读。

例如 `jsonb_exists_all('{"x":2,"y":5}'::jsonb, ARRAY['x','y'])` 检查两个键是否同时存在。

### array_to_json

- `array_to_json(anyarray [, pretty_bool])` → json。把整个 SQL 数组转为一个 JSON 数组值。 例如 `array_to_json(ARRAY[3,5])`。

### json_agg

- `json_agg(any)` → array-json。把各输入行的值组成一个 JSON 数组。

### json_append / json_array_append

- `json_append/json_array_append(json, [VARIADIC "any"])` → json。

### json_array

- `json_array([VARIADIC "any"])` → json。构造新的数组值。

### json_array_element / jsonb_array_element

- `json_array_element(array-json, integer) / jsonb_array_element(array-jsonb, integer)` → json、jsonb。取指定下标的单个元素；带 text 的形式返回文本。

### json_array_element_text / jsonb_array_element_text

- `json_array_element_text(array-json, integer) / jsonb_array_element_text(array-jsonb, integer)` → text、text。取指定下标的单个元素；带 text 的形式返回文本。

### json_array_elements / jsonb_array_elements

- `json_array_elements(array-json) / jsonb_array_elements(array-jsonb)` → json、jsonb。一个数组产生多行。 例如 `SELECT * FROM json_array_elements('[3,5]'::json)`。

### json_array_elements_text / jsonb_array_elements_text

- `json_array_elements_text(array-json) / jsonb_array_elements_text(array-jsonb)` → text、text。将一个 JSON 数组展开为多行文本。示例 `json_array_elements_text('[3,5]'::json)`。

### json_array_insert

- `json_array_insert(json, [VARIADIC "any"])` → json。

### json_array_length / jsonb_array_length

- `json_array_length(array-json) / jsonb_array_length(array-jsonb)` → integer。计数最外层数组元素。示例 `json_array_length('[3,5]'::json)`。

### json_build_array

- `json_build_array( [VARIADIC "any"] )` → array-json。构造新的数组值。

### json_build_object

- `json_build_object( [VARIADIC "any"] )` → object-json。从键值输入构造对象，键数应与值数相配。

### json_contains

- `json_contains(target_json, candidate_json[, json_path])` 测试候选值或路径的包含关系。

### json_contains_path

- `json_contains_path(json, mode_str, [VARIADIC text])` 测试候选值或路径的包含关系。

### json_depth

- `json_depth(json)` → int。

### json_each / jsonb_each

- `json_each(object-json) / jsonb_each(object-jsonb)` → text / json / jsonb（依输入或兼容配置）。将对象转换为多行键值对。

### json_each_text / jsonb_each_text

- `json_each_text(object-json) / jsonb_each_text(object-jsonb)` → text。将对象转换为多行键值对。

### json_extract

- `json_extract(json, [VARIADIC text])` → json。按 JSON 路径取值，需确认兼容模式和路径写法。

### json_extract_path / jsonb_extract_path

- `json_extract_path(json, VARIADIC text[]) / jsonb_extract_path(jsonb, VARIADIC text[])` → json、jsonb。依次沿路径取值，注意区分 SQL NULL 与 JSON null。

### json_extract_path_op / jsonb_extract_path_op

- `json_extract_path_op(json, text[]) / jsonb_extract_path_op(jsonb, text[])` → json、jsonb。

### json_extract_path_text / jsonb_extract_path_text

- `json_extract_path_text(json, VARIADIC text[]) / jsonb_extract_path_text(jsonb, VARIADIC text[])` → text、text。依次沿路径取值，注意区分 SQL NULL 与 JSON null。

### json_extract_path_text_op / jsonb_extract_path_text_op

- `json_extract_path_text_op(json, text[]) / jsonb_extract_path_text_op(jsonb, text[])` → text、text。

### json_insert

- `json_insert(json, [VARIADIC any])` → json。对输入 JSON 计算新值，核对路径不存在时的行为。

### json_keys

- `json_keys(json[, json_path])` → json。

### json_length

- `json_length(json[, json_path])` → int。

### json_merge

- `json_merge([VARIADIC any])` → json。

### json_object

- `json_object(text[]) / json_object(text[], text[])` → object-json。从键值输入构造对象，键数应与值数相配。
- `json_object([VARIADIC "any"] )` → json。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从键值输入构造对象，键数应与值数相配。

### json_object_agg

- `json_object_agg(any, any)` → object-json。聚合键值对形成 JSON 对象。

### json_object_field / jsonb_object_field

- `json_object_field(object-json, text) / jsonb_object_field(object-jsonb, text)` → json、json。按键取值，后缀 text 返回文本，便于与普通字符串列比较。

### json_object_field_text / jsonb_object_field_text

- `json_object_field_text(object-json, text) / jsonb_object_field_text(object-jsonb, text)` → text、text。按键取值，后缀 text 返回文本，便于与普通字符串列比较。

### json_object_keys / jsonb_object_keys

- `json_object_keys(object-json) / jsonb_object_keys(object-jsonb)` → SETOF text。逐行列出最外层键。

### json_populate_record / jsonb_populate_record

- `json_populate_record(anyelement, object-json [, bool]) / jsonb_populate_record(anyelement, object-jsonb [, bool])` → anyelement、anyelement。按目标字段名和类型把 JSON 转为一条或多条关系行。

### json_populate_record_set / jsonb_populate_record_set

- `json_populate_record_set(anyelement, array-json [, bool]) / jsonb_populate_record_set(anyelement, array-jsonb [, bool])` → setof anyelement、setof anyelement。按目标字段名和类型把 JSON 转为一条或多条关系行。

### json_quote

- `json_quote(text)` → json。

[华为云 GaussDB 集中式 V2.0-8.x · JSON/JSONB支持的函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2032.html)
