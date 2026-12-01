# Calcite SQL/JSON 谓词、路径与构造选项

> 检查 JSON 文本有效性，在缺失路径时指定缺省值，区分标量和容器，或聚合有空值的 JSON 时读。

`text IS [NOT] JSON [VALUE]` 返回文本是否表示有效 JSON，SCALAR、OBJECT、ARRAY 限制值种类。实测
`'[2]' IS JSON ARRAY` 返回 TRUE。SQL NULL 和 JSON 文本 `'null'` 含义不同。

JSON_EXISTS 返回 BOOLEAN；JSON_VALUE 提取标量并可指定 RETURNING 类型；JSON_QUERY 返回对象或数组的
JSON 文本。路径的 lax 模式容忍部分结构错配，strict 模式将不匹配作为错误。ON EMPTY 指定没有命中时的行为，ON ERROR
指定错误时的行为。实测以下查询返回 INTEGER 7。

```sql
SELECT JSON_VALUE('{}', 'lax $.missing' RETURNING INTEGER
                  DEFAULT 7 ON EMPTY)
```

`JSON_QUERY(doc, path WITH UNCONDITIONAL ARRAY WRAPPER)` 可把结果始终包装为数组。
CONDITIONAL 只在需要时包装，WITHOUT 读取符合容器要求的值。使用 EMPTY ARRAY、EMPTY OBJECT、NULL 或
ERROR 时，按对应 ON EMPTY / ON ERROR 子句选择结果。

JSON_OBJECT、JSON_OBJECTAGG 的成员可写作 KEY name VALUE expr。JSON_ARRAY、JSON_ARRAYAGG
传入值。`FORMAT JSON` 将输入文本作为 JSON 片段嵌入，普通字符值会编码成 JSON 字符串。对象默认 NULL ON NULL，数组默认
ABSENT ON NULL，可显式切换。聚合放在 GROUP BY 查询层；数组需要特定顺序时，在支持的聚合形式内给出 ORDER BY。

JSON_SET、JSON_INSERT、JSON_REPLACE 接受路径和值的配对参数，分别用于设置、仅新增、仅替换；JSON_REMOVE
只传待删除的路径。返回的是变更后的 JSON 文本。在只读查询中它们用于计算结果列。本版本上游将关系投影 JSON_TABLE 列为未实现。

来源为
[Calcite 1.35.0 JSON 函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#json-functions)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
