# PostgreSQL

<!-- markdownlint-configure-file
{ "MD043": { "match_case": true, "headings": [
  "# PostgreSQL", "## identifiers", "## date", "## month_bucket"
] } }
-->

## identifiers

引用表名或列名时，用双引号保留物理名称的大小写，例如 `"OrderDate"`。带模式名时分别引用，例如 `"sales"."Orders"`。未加引号的名称会折叠为小写。

## date

按自然年月汇总日期或时间戳列时，用 `{{month_bucket}}` 得到年月文本。例如，2024 年和 2025 年的一月分别得到 `2024-01`、`2025-01`，按此值分成两组。

取月份数字时，用 `EXTRACT(MONTH FROM date_column)` 得到 1 至 12 的数值。例如，两个年份的一月都得到 1，十一月得到 11。

带时区的时间戳按会话时区取年月。作者指定业务时区时，先将时间戳转换到该时区。

## month_bucket

TO_CHAR(date_column, 'YYYY-MM')
