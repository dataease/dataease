# DataEase Calcite

<!-- markdownlint-configure-file
{ "MD043": { "match_case": true, "headings": [
  "# DataEase Calcite", "## identifiers", "## date", "## month_bucket"
] } }
-->

## identifiers

DataEase 的 Calcite 使用 JAVA 词法规则。需要引用表名或列名时，使用反引号，例如 `` `column_name` ``。

## date

按自然年月汇总日期或时间戳列时，用 `{{month_bucket}}` 截断到所属月份的月初，保留年份。例如 2024 年和 2025 年的一月分别落在 2024-01-01、2025-01-01。按此值分组。

取月份数字时，用 `EXTRACT(MONTH FROM date_column)`，返回 1 至 12。不同年份的一月都返回 1。

## month_bucket

FLOOR(date_column TO MONTH)
