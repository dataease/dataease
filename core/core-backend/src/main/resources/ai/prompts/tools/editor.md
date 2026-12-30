# 编辑器工具

## find_historical_step

查找本会话的原始步骤证据。例如查某表的时间字段用 get_table_fields，查上一次校验的公式用 propose_calc_field 和 latest。

## find_historical_step.action

原工具名称。按确切步骤编号查询且动作未知时填 `*`。

## find_historical_step.subject

确切表名、建议的字段名或公式表达式。未指定时填 `*`。

## find_historical_step.fields

用英文逗号分隔确切物理列名，最多 32 个。查时间字段用 temporal，查已记录的列数用 #count，查列名用 #names，两者都要用 #count,#names，只查状态用 `*`。列名含逗号或与保留词重名时，传入 JSON 字符串数组的序列化文本。

## find_historical_step.selection

第 N 步用 last.N，第 A 次回答的第 N 步用 A.N。按线索查找用 any，取最近一次匹配用 latest，限定数据源用 `source:<确切数据源名>`，限定回答用回答编号。

## list_dialect_topics

检索本次执行方言的专题，返回稳定 ID、标题、读取条件和可选的 nextOffset。

## list_dialect_topics.query

填业务关键词、函数名或别名。多个词用空格分隔。无匹配时换词或填 `*` 浏览目录。

## list_dialect_topics.offset

首次填 `0`。同一关键词继续浏览时，填上次返回的 nextOffset 数字字符串。

## read_dialect_guide

按目录 ID 读取当前执行方言的一篇正文。跨专题问题可分别调用。

## read_dialect_guide.topic

当前方言的确切专题 ID。遇到 UNKNOWN_TOPIC 时核对已返回的 ID，信息不足再换关键词或翻页检索。

## revalidate_current_formula

单独复核发问时的编辑器草稿，返回校验结论或无法预览的原因。

## followUp

需要在建议卡后解释或追问时填 true。默认省略，通常生成可应用的卡片后即结束回答。

## propose_calc_field

提交单个明细或聚合表达式，核对引用并在草稿副本中预览。

## propose_calc_field.expression

计算字段表达式。将字段或参数的 `fields[].reference` 完整放入一对方括号，保留其中用于区分同名项的后缀。

## propose_calc_field.name

建议的字段名称。

## propose_calc_field.groupType

维度填 d，度量填 q。

## propose_calc_field.deType

按结果类型填写字符串。文本用 `"0"`，日期用 `"1"`，整数用 `"2"`，小数用 `"3"`，地理用 `"5"`，URL 用 `"7"`。

## calc_argument_invalid

当前公式中有单独作为参数的单词不能直接使用。若需要修正，请保留用户要求的字段和计算含义，改用等价表达式并验证。涉及单位换算时可改用更小的单位，求完整单位数时优先考虑当前方言的整数除法运算符，核对负值的取整方向。不要重复原式或提交无关的常量试探。
