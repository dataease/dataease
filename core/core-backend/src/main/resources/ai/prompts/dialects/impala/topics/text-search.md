# Impala 查找、正则、JSON 与相似度

> 在 Apache Impala 4.5.0 搜索子串、按 RE2 正则提取、解析 URL 与 JSON 或比较文本距离时读。

## INSTR

在第一个字符串中查找第二个，可指定起点和第几次匹配。位置从 1 开始，未命中为 0。

`(STRING, STRING)` / `(STRING, STRING, BIGINT)` / `(STRING, STRING, BIGINT, BIGINT)` → `INT`

示例 `INSTR('banana', 'an', 1, 2)`

## LOCATE

返回子串在目标串的位置（从 1 开始，未命中为 0），子串在前。

`(STRING, STRING)` / `(STRING, STRING, BIGINT)` → `INT`

示例 `LOCATE('an', 'banana')`

## REGEXP_ESCAPE

将正则元字符转义，以字面形式参与匹配。

`(STRING)` → `STRING`

示例 `REGEXP_ESCAPE('a.b')`

## REGEXP_EXTRACT

按 RE2 模式提取捕获组。0 表示整个匹配。

`(STRING, STRING, BIGINT)` → `STRING`

示例 `REGEXP_EXTRACT('id=42', 'id=([0-9]+)', 1)`

## REGEXP_REPLACE

用第三参数替换正则匹配段。

`(STRING, STRING, STRING)` → `STRING`

示例 `REGEXP_REPLACE('x11y22', '[0-9]+', '#')`

## REGEXP_LIKE

测试 RE2 模式，匹配参数 i 表示忽略大小写。

`(STRING, STRING)` / `(STRING, STRING, STRING)` → `BOOLEAN`

示例 `REGEXP_LIKE('Abc', '^a', 'i')`

## REGEXP_MATCH_COUNT

统计正则模式的匹配次数。

`(STRING, STRING)` / `(STRING, STRING, INT, STRING)` → `INT`

示例 `REGEXP_MATCH_COUNT('ababa', 'a')`

## FIND_IN_SET

逗号分隔列表中的位置，从 1 开始，未命中为 0。

`(STRING, STRING)` → `INT`

示例 `FIND_IN_SET('b', 'a,b,c')`

## PARSE_URL

按部位名提取 URL，在 QUERY 下可按键取值。

`(STRING, STRING)` / `(STRING, STRING, STRING)` → `STRING`

示例 `PARSE_URL('https://example.com/p?q=1', 'QUERY', 'q')`

## GET_JSON_OBJECT

取 JSON 路径匹配的内容，返回字符串。数据库空值与字符串 NULL 需区分。

`(STRING, STRING)` → `STRING`

示例 `GET_JSON_OBJECT('{"item":2}', '$.item')`

## LEVENSHTEIN / LE_DST

计算插入、删除、替换所需的最少编辑次数。

`(STRING, STRING)` → `INT`

示例 `LEVENSHTEIN('kitten', 'sitting')`

## DAMERAU_LEVENSHTEIN / DLE_DST

编辑距离还计入相邻字符交换。

`(STRING, STRING)` → `INT`

示例 `DAMERAU_LEVENSHTEIN('ab', 'ba')`

## JARO_DISTANCE / JARO_DST

Jaro 距离，越小越接近。

`(STRING, STRING)` → `DOUBLE`

示例 `JARO_DISTANCE('kitten', 'sitting')`

## JARO_SIMILARITY / JARO_SIM

Jaro 相似度，越大越接近。

`(STRING, STRING)` → `DOUBLE`

示例 `JARO_SIMILARITY('kitten', 'sitting')`

## JARO_WINKLER_DISTANCE / JW_DST

带前缀加权的 Jaro-Winkler 距离。

`(STRING, STRING)` / `(STRING, STRING, DOUBLE)` / `(STRING, STRING, DOUBLE, DOUBLE)` → `DOUBLE`

示例 `JARO_WINKLER_DISTANCE('apple', 'apply')`

## JARO_WINKLER_SIMILARITY / JW_SIM

带前缀加权的 Jaro-Winkler 相似度。

`(STRING, STRING)` / `(STRING, STRING, DOUBLE)` / `(STRING, STRING, DOUBLE, DOUBLE)` → `DOUBLE`

示例 `JARO_WINKLER_SIMILARITY('apple', 'apply')`
