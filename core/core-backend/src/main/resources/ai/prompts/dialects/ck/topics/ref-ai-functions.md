# ai-functions · aiClassify 至 aiTranslate

> 核对已有查询使用的 AI 函数对外部模型、授权和配额的依赖时读。

这些函数通过服务器配置的模型服务传送输入，可能产生费用。只有在业务明确允许向该服务发送输入、用户有执行权限且已配置配额时才适用。普通业务查询与本地预览不主动触发外发。

### aiClassify

`aiClassify(collection, text, categories[, temperature])`

适用于 26.4.0 起。别名 AIClassify。提供的类别标签之一；如果请求失败且禁用了 ai_function_throw_on_error，则返回该列类型的默认值 (空字符串) 。String

### aiEmbed

`aiEmbed(collection, text[, dimensions])`

适用于 26.6.0 起。嵌入向量；如果输入为 NULL 或空值、请求失败且禁用了 ai_function_throw_on_error，或者超出配额且禁用了 ai_function_throw_on_quota_exceeded，则返回空数组。Array(Float32)

### aiExtract

`aiExtract(collection, text, instruction_or_schema[, temperature])`

适用于 26.4.0 起。别名 AIExtract。单个提取值 (指令模式) 或 JSON 对象字符串 (schema 模式) 。如果请求失败且禁用了 ai_function_throw_on_error，则返回该列类型的默认值 (空字符串) 。String

### aiGenerate

`aiGenerate(collection, prompt[, system_prompt[, temperature]])`

适用于 26.4.0 起。别名 AIGenerate。生成的文本响应；如果请求失败且禁用了 ai_function_throw_on_error，则返回该列类型的默认值 (空字符串) 。String

### aiTranslate

`aiTranslate(collection, text, target_language[, instructions[, temperature]])`

适用于 26.4.0 起。别名 AITranslate。转换后的文本；如果请求失败且 ai_function_throw_on_error 被禁用，则返回列类型的默认值 (空字符串) 。String
