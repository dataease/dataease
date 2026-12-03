# JSON 构造 · JSON_OBJECT 至 JSON_ARRAY

> 需要 JSON 构造的签名、输入条件或返回值时读。JSON_OBJECT、JSON_ARRAY。

## JSON_OBJECT

`JSON_OBJECT( [{{[KEY] string VALUE expression} | {string : expression}} [,...] ] [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE KEYS ] )`

根据键值对构造 JSON 对象。WITH UNIQUE KEYS 要求键唯一，ABSENT ON NULL 可省略空值键。

示例 `JSON_OBJECT(KEY 'id' VALUE 7)`。本例返回 `JSON`，`{"id":7}`。

## JSON_ARRAY

`JSON_ARRAY( [expression [,...]]|{(query) [FORMAT JSON]} [ { NULL | ABSENT } ON NULL ] )`

按参数顺序构造 JSON 数组，可用 NULL ON NULL 保留空位置，FORMAT JSON 把有效 JSON 文本当作结构。

示例 `JSON_ARRAY(1,NULL,3 NULL ON NULL)`。本例返回 `JSON`，`[1,null,3]`。
