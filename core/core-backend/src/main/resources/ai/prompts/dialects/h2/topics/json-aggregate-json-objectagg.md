# JSON 聚合 · JSON_OBJECTAGG 至 JSON_ARRAYAGG

> 需要 JSON 聚合的签名、输入条件或返回值时读。JSON_OBJECTAGG、JSON_ARRAYAGG。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## JSON_OBJECTAGG

`JSON_OBJECTAGG( {[KEY] string VALUE value} | {string : value} [ { NULL | ABSENT } ON NULL ] [ { WITH | WITHOUT } UNIQUE KEYS ] ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

每行提供文本键与值，构造一个 JSON 对象。空键无效，可要求键唯一。

示例 `SELECT JSON_OBJECTAGG(KEY CAST(x AS VARCHAR) VALUE y) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `JSON`，`{"1":4,"2":7,"3":10}`。

## JSON_ARRAYAGG

`JSON_ARRAYAGG( [ DISTINCT|ALL ] expression [ ORDER BY sortSpecificationList ] [ { NULL | ABSENT } ON NULL ] ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

把排序后的行收集为 JSON 数组，NULL ON NULL 与 ABSENT ON NULL 决定空值处理。

示例 `SELECT JSON_ARRAYAGG(y ORDER BY x DESC) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `JSON`，`[10,7,4]`。
