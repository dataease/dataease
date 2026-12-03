SQL 使用三值逻辑。条件的 TRUE、FALSE、NULL 分别表示真、假、未知。WHERE 仅保留真。用 IS NULL 检查空值。
`FALSE AND NULL` 为假，`TRUE OR NULL` 为真，`NOT (NULL::boolean)` 仍为 NULL。NOT、AND、OR 的优先级依次降低，组合业务条件时可加括号明确顺序。
