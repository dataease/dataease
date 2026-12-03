# MariaDB 的 JSON 标量与路径存在性

> 按 JSON 路径取城市名、区分缺键与显式空值或选择 JSON_VALUE 时读。

`JSON_VALUE(payload, '$.city')`

`JSON_VALUE` 取单个标量。键缺失、值为 JSON null、取到数组或对象时，结果均为 SQL NULL。
需要区分时，先检查输入是否为 SQL NULL，再用 `JSON_EXISTS(payload,'$.city')` 测路径是否存在，
用 `JSON_TYPE(JSON_EXTRACT(payload,'$.city'))` 看类型。
显式 JSON null 对应存在标记 1 和类型文本 `'NULL'`，缺键对应存在标记 0。

10.6 起可在单源数据集 SQL 中用 JSON_TABLE 将数组展开为行，并为 COLUMNS 显式声明类型。计算字段需要这些值时引用 SQL 输出的标量列。
