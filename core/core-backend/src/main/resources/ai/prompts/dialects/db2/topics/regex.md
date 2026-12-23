# 正则匹配、计数、定位与分组提取

> 需要正则筛选、提取第几次匹配、报告匹配位置或替换文本时读。

正则使用 ICU。可选 start 从 1 开始；flags 传字符串，例如 i 表示不区分大小写。出现 occurrence、group 等位置参数时，按从左至右的顺序填写前置参数。

### REGEXP_LIKE

`REGEXP_LIKE(s, pattern [, start [, flags [, units]]])`。在可用谓词的位置判断是否匹配。例如 `CASE WHEN REGEXP_LIKE('A12','[0-9]+') THEN 1 ELSE 0 END`。

### REGEXP_COUNT / REGEXP_MATCH_COUNT

`REGEXP_COUNT(s, pattern [, start [, flags [, units]]])`。返回匹配数量；未匹配为 0。例如 `REGEXP_COUNT('a2b3','[0-9]')`。

### REGEXP_SUBSTR / REGEXP_EXTRACT

`REGEXP_SUBSTR(s, pattern [, start [, occurrence [, flags [, group [, units]]]]])`。返回指定匹配或其中捕获组的子串，未匹配返回 NULL。例如 `REGEXP_SUBSTR('A12-B3','[0-9]+')`。

### REGEXP_INSTR

`REGEXP_INSTR(s, pattern [, start [, occurrence [, return_option [, flags [, group [, units]]]]]])`。返回匹配起点或终点之后的位置，未找到为 0。例如 `REGEXP_INSTR('A12','[0-9]+')`。

### REGEXP_REPLACE

`REGEXP_REPLACE(s, pattern [, replacement [, start [, occurrence [, flags [, units]]]]])`。返回替换后的文本；occurrence 为 0 表示替换全部匹配项。例如 `REGEXP_REPLACE('a2b3','[0-9]','X')`。
