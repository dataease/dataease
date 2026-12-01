# Oracle 19c 包函数、LOB 长度与字符串相似度

> 查询库内 CLOB/BLOB 或对文字做近似匹配，且当前用户具有包的执行权限时读。

### DBMS_LOB.GETLENGTH

`DBMS_LOB.GETLENGTH(lob_loc)`

CLOB 返回字符数，BLOB 返回字节数。举例 SELECT DBMS_LOB.GETLENGTH(TO_CLOB('abc')) FROM dual 得到 3。 连接用户须能执行该包并读取源列。

### DBMS_LOB.SUBSTR

`DBMS_LOB.SUBSTR(lob_loc, amount, offset)`

从 1 起算，CLOB 结果为字符，BLOB 结果为 RAW。长度还受 SQL 标量缓冲区的限制。 连接用户须能执行该包并读取源列。

### DBMS_LOB.COMPARE

`DBMS_LOB.COMPARE(lob1, lob2 [, amount [, offset1 [, offset2]]])`

在选定范围比较兼容类型的两个库内 LOB。相同内容返回 0。 连接用户须能执行该包并读取源列。

### UTL_MATCH.EDIT_DISTANCE

`UTL_MATCH.EDIT_DISTANCE(s1, s2)`

输入两个 VARCHAR2 值，计算编辑次数，完全一致时为 0。需要 UTL_MATCH 的执行权限。

### UTL_MATCH.EDIT_DISTANCE_SIMILARITY

`UTL_MATCH.EDIT_DISTANCE_SIMILARITY(s1, s2)`

输入两个 VARCHAR2 值，计算归一化整数相似度，完全一致时为 100。需要 UTL_MATCH 的执行权限。

### UTL_MATCH.JARO_WINKLER

`UTL_MATCH.JARO_WINKLER(s1, s2)`

输入两个 VARCHAR2 值，计算Jaro-Winkler 浮点相似度，完全一致时为 1。需要 UTL_MATCH 的执行权限。

### UTL_MATCH.JARO_WINKLER_SIMILARITY

`UTL_MATCH.JARO_WINKLER_SIMILARITY(s1, s2)`

输入两个 VARCHAR2 值，计算归一化整数相似度，完全一致时为 100。需要 UTL_MATCH 的执行权限。
