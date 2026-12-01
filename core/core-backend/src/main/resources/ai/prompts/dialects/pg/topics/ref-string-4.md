# 文本与正则函数 · unicode_assigned 至 运算符与谓词

> 查找、拼接、规范化、替换或拆分文本时读。

字符位置从 1 起计。长度、编码字节与显示宽度各自不同。默认排序规则 en_US.utf8，实际库的编码、排序规则决定大小写与比较。

## unicode_assigned

检查字符串中所有码点是否已获 Unicode 分配，要求 UTF8。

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

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-string.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
