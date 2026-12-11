# 编辑器工具

## find_historical_step

按编号或线索查找本会话的历史步骤。只读取作者所问的原有证据。

## find_historical_step.action

原工具名称。按确切步骤编号查询且动作未知时填 `*`。

## find_historical_step.subject

确切表名、建议的字段名或公式表达式。未指定时填 `*`。

## find_historical_step.fields

用英文逗号分隔确切物理列名，最多 32 个。查时间字段用 temporal，查已记录的列数用 #count，查列名用 #names，两者都要用 #count,#names，只查状态用 `*`。列名含逗号或与保留词重名时，传入 JSON 字符串数组的序列化文本。

## find_historical_step.selection

最近一次回答的第 N 步用 last.N，第 A 次回答的第 N 步用 A.N。按其他线索查找时用 any；取最近一次匹配用 latest；按数据源查找用 `source:<确切数据源名>`；指定回答时填回答编号。

## list_dialect_topics

检索本次执行方言的专题。返回稳定 ID、标题、读取条件；有下一页时返回 nextOffset。

## list_dialect_topics.query

填一个业务关键词、函数名或别名。浏览目录填 `*`。无匹配时换关键词或浏览目录。

## list_dialect_topics.offset

首次填 `0`。同一关键词继续浏览时，填上次返回的 nextOffset 数字字符串。

## read_dialect_guide

按目录 ID 读取当前执行方言的一篇正文。跨专题问题可分别调用。

## read_dialect_guide.topic

填 list_dialect_topics 返回的确切 ID。遇到 UNKNOWN_TOPIC 时重新检索当前目录。

## revalidate_current_formula

复核发问时固定的原公式，返回预览结论或手动校验提示。

## followUp

默认省略，生成可应用的建议卡后立即结束回答。作者要求解释且尚未说明，或需要结合工具结果继续回答时，填 true，在工具返回后补充正文。

## propose_calc_field

提交一个明细或聚合公式，核对字段引用。支持自动校验时在草稿副本中预览，否则返回待手动校验的草稿。

## propose_calc_field.expression

计算字段表达式。将字段或参数的 `fields[].reference` 完整放入一对方括号，保留其中用于区分同名项的后缀。

## propose_calc_field.name

建议的字段名称。

## propose_calc_field.groupType

维度填 d，度量填 q。

## propose_calc_field.deType

按结果类型填写字符串。文本用 `"0"`，日期用 `"1"`，整数用 `"2"`，小数用 `"3"`，地理用 `"5"`，URL 用 `"7"`。
