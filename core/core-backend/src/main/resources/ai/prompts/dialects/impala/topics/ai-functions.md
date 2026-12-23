# Impala 外部模型文本函数

> 在 Apache Impala 4.5.0 确认 SQL 中的 AI_GENERATE_TEXT 参数、外部服务条件和返回值时读。

## AI_GENERATE_TEXT_DEFAULT

通过集群配置的端点、模型和凭据生成文本。会发送提示至外部服务。只在允许发送此数据、已配置服务时使用。

`(STRING)` → `STRING`

示例 `AI_GENERATE_TEXT_DEFAULT('Hello')`

## AI_GENERATE_TEXT

4.5.0 注册六个字符串参数，依次为端点、提示、模型、凭据、平台参数和 Impala 选项。空配置依赖集群默认值，结果随外部模型变化。

`(STRING, STRING, STRING, STRING, STRING, STRING)` → `STRING`

示例 `AI_GENERATE_TEXT(NULL, 'Hello', NULL, NULL, NULL, NULL)`
