# GaussDB JSON 与 JSONB（json_remove 至 to_jsonb）

> 解析嵌套属性、展开数组、构造对象和转为关系行时读。

### json_remove

- `json_remove(json, [VARIADIC text])` → json。对输入 JSON 计算新值，核对路径不存在时的行为。

### json_replace

- `json_replace(json, [VARIADIC any])` → json。对输入 JSON 计算新值，核对路径不存在时的行为。

### json_search

- `json_search(json, mode_str, search_str, escape_char, json_path)` → text。

### json_set

- `json_set(json, [VARIADIC any])` → json。对输入 JSON 计算新值，核对路径不存在时的行为。

### json_to_record

- `json_to_record(object-json, bool) / json_to_record(object-json)` → record。按目标字段名和类型把 JSON 转为一条或多条关系行。

### json_to_recordset

- `json_to_recordset(array-json, bool)` → set of record。按目标字段名和类型把 JSON 转为一条或多条关系行。

### json_type

- `json_type(json)` → text。返回 JSON 值类别，区分对象、数组、数字等。

### json_typeof / jsonb_typeof

- `json_typeof(json) / jsonb_typeof(jsonb)` → text、text。返回 JSON 值类别，区分对象、数组、数字等。示例 `json_typeof('[3,5]'::json)`。

### json_unquote

- `json_unquote(json)` → text。

### json_valid

- `json_valid(json)` → bigint。检验输入是否满足 JSON 格式。

### jsonb_build_object

- `jsonb_build_object( [VARIADIC "any"] )` → object-jsonb。从键值输入构造对象，键数应与值数相配。

### jsonb_cmp

- `jsonb_cmp(jsonb, jsonb)` → integer。

### jsonb_contained

- `jsonb_contained(jsonb, jsonb)` → bool。比较 JSONB 的包含方向。

### jsonb_contains

- `jsonb_contains(jsonb, jsonb)` → bool。比较 JSONB 的包含方向。

### jsonb_eq

- `jsonb_eq(jsonb, jsonb)` → bool。

### jsonb_exists

- `jsonb_exists(jsonb, text)` → bool。判断顶层键或元素存在性，区分单键、任意和全部。

### jsonb_exists_all

- `jsonb_exists_all(jsonb, text[])` → bool。判断顶层键或元素存在性，区分单键、任意和全部。

### jsonb_exists_any

- `jsonb_exists_any(jsonb, text[])` → bool。判断顶层键或元素存在性，区分单键、任意和全部。

### jsonb_ge

- `jsonb_ge(jsonb, jsonb)` → bool。

### jsonb_gt

- `jsonb_gt(jsonb, jsonb)` → bool。

### jsonb_hash

- `jsonb_hash(jsonb)` → integer。

### jsonb_le

- `jsonb_le(jsonb, jsonb)` → bool。

### jsonb_lt

- `jsonb_lt(jsonb, jsonb)` → bool。

### jsonb_ne

- `jsonb_ne(jsonb, jsonb)` → bool。

### row_to_json

- `row_to_json(record [, pretty_bool])` → json。把一条关系行编码为带属性的 JSON 对象。

### to_json

- `to_json(anyelement)` → json。

### to_jsonb

- `to_jsonb(anyelement)` → jsonb。

[华为云 GaussDB 集中式 V2.0-8.x · JSON/JSONB支持的函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2032.html)
