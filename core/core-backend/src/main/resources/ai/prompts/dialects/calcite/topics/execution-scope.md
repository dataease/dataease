# DataEase 跨源 Calcite 执行范围、下推和可选扩展

> 确认后端方言函数能否用于跨源 SQL、注册函数能否本地执行，或需要空间扩展、自定义函数、提示时读。

跨源自定义 SQL 使用 DataEase 自带的 calcite-core 1.35.40（de 分类包）。默认解析器 SqlParserImpl 使用
JAVA 词法、标识符不区分大小写、fun=all、默认空值排序 LAST。中文标题和函数名都可用来查专题；示例标明“实测”时对应这个包的常量或
VALUES 查询。

1. 先用本宿主语法解析 SQL。启用兼容函数库会增加可查找的运算符；词法、关键字及 parserFactory 由当前连接决定。例：DATEADD、
   DATEDIFF、DATE_PART 的兼容单位写法要求另一解析器，跨源优先 TIMESTAMPADD、TIMESTAMPDIFF、EXTRACT。
2. 区分验证通过和结果可执行。若登记项仅在特定后端有执行实现，需该适配器将正确的表达式下推到兼容后端。某个后端能在直连执行函数，不能证明跨源连接、
   聚合或另一个适配器也能执行。例如本地对 DATE_FORMAT 的时间戳输入可推导文本结果，但无法生成该常量查询的执行计划。
3. 通过授权源的实际预览核对行数、类型、空值、时区与结果。需要确定跨源支持时，优先本宿主有实测的公共写法，如用 FLOOR(ts TO MONTH) 分组。
   单源直连按该源单独查阅方言。
4. 在计算字段中只使用编辑器当前允许的可绑定表达式。带 FROM、JOIN、窗口表函数或子查询的完整 SELECT 例用于自定义 SQL；
   公式能否应用以该编辑器对当前字段、粒度和公式的校验为准。

空间库是单独扩展。上游的 POINT、LINESTRING、POLYGON、GEOMETRYCOLLECTION 等可用 WKT/WKB 表示，
ST_GeomFromText 解析 WKT，ST_AsText 输出 WKT，ST_Intersects 判断相交，ST_Area 计算面积。
实际宿主没有注册这些 ST 函数，默认一致性级别拒绝 GEOMETRY。仅在确认另一个执行环境显式启用扩展后使用其空间文档。

用户函数、用户聚合和表函数需由该 schema 提供。已声明具名与可选参数时可写 `f(a => 3, c => 2)`；只对声明为可选的位置使用
DEFAULT。提示可以跟在 SELECT 或表引用之后，如 `SELECT /*+ hint_name */ ...`；语法被解析后，只有注册了该提示的规
划器会采取对应动作。TABLESAMPLE、流式 SELECT STREAM、扩展列和系统版本表还分别依赖表模型、适配器或一致性级别。DDL、SET、
CALL 及改变序列状态的操作超出只读查询范围。

来源为
[Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md)
和 DataEase 的 CalciteProvider.initConnection。核对日期 2026-12-01。
