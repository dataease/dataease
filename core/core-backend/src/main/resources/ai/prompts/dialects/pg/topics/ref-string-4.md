# 文本与正则函数 · unicode_assigned 至 运算符与谓词

> 核对 Unicode 码点是否已分配、解析转义或转大写时读。

Unicode 码点检查取决于数据库编码和服务器版本；UPPER 的大小写转换取决于表达式的排序规则。

## unicode_assigned

PostgreSQL 17 起提供。检查字符串中所有码点是否已获 Unicode 分配，要求 UTF8。

- `unicode_assigned(text) → boolean`

目录重载（参数 → 返回）

- `unicode_assigned(text) → boolean`

例如 `unicode_assigned('月')`。该样例得到 `t`。

## unistr

解析文本中的 Unicode 转义。

- `unistr(text) → text`

目录重载（参数 → 返回）

- `unistr(text) → text`

例如 `unistr('Q')`。该样例得到 `Q`。

## upper

initcap / lower / upper，分别将单词首字母大写、转小写或转大写。大小写转换受排序规则影响。

- `upper(text) → text`

目录重载（参数 → 返回）

- `upper(text) → text`

例如 `upper('north ZONE')`。该样例得到 `NORTH ZONE`。

## 运算符与谓词

- `text || text → text`
- `text || anynonarray → text`
- `anynonarray || text → text`
- `text ^@ text → boolean`
