# 文本与正则函数 · position 至 repeat

> 查找、拼接、规范化、替换或拆分文本时读。

字符位置从 1 起计。长度、编码字节与显示宽度各自不同。默认排序规则 en_US.utf8，实际库的编码、排序规则决定大小写与比较。

## position

返回子串首次出现的字符位置。未找到返回 0。两种调用的参数顺序不同。

- `position(substring text IN string text) → integer`

目录重载（参数 → 返回）

- `position(text, text) → integer`

例如 `position('Q' in 'FY25Q2')`。该样例得到 `5`。

## quote_ident

给名称加上必要的标识符引用。

- `quote_ident(text) → text`

目录重载（参数 → 返回）

- `quote_ident(text) → text`

例如 `quote_ident('Q Total')`。该样例得到 `"Q Total"`。

## quote_literal

将值表示成可引用的 SQL 字面量。空值输入时前者返回 SQL NULL，后者返回文本 NULL。

- `quote_literal(text) → text`
- `quote_literal(anyelement) → text`

目录重载（参数 → 返回）

- `quote_literal(anyelement) → text`
- `quote_literal(text) → text`

例如 `quote_literal('A''B')`。该样例得到 `'A''B'`。

## quote_nullable

将值表示成可引用的 SQL 字面量。空值输入时前者返回 SQL NULL，后者返回文本 NULL。

- `quote_nullable(text) → text`
- `quote_nullable(anyelement) → text`

目录重载（参数 → 返回）

- `quote_nullable(anyelement) → text`
- `quote_nullable(text) → text`

例如 `quote_nullable('A''B')`。该样例得到 `'A''B'`。

## regexp_count

统计匹配次数，可给起始位置与标志。

- `regexp_count(string text, pattern text [, start integer [, flags text ] ]) → integer`

目录重载（参数 → 返回）

- `regexp_count(text, text) → integer`
- `regexp_count(text, text, integer) → integer`
- `regexp_count(text, text, integer, text) → integer`

例如 `regexp_count('A4-B2','[0-9]')`。该样例得到 `2`。

## regexp_instr

返回指定次数匹配的起始或结束位置。无匹配为 0。

- `regexp_instr(string text, pattern text [, start integer [, N integer [, endoption integer [, flags text [, subexpr integer ] ] ] ] ]) → integer`

目录重载（参数 → 返回）

- `regexp_instr(text, text) → integer`
- `regexp_instr(text, text, integer) → integer`
- `regexp_instr(text, text, integer, integer) → integer`
- `regexp_instr(text, text, integer, integer, integer) → integer`
- `regexp_instr(text, text, integer, integer, integer, text) → integer`
- `regexp_instr(text, text, integer, integer, integer, text, integer) → integer`

例如 `regexp_instr('A4-B2','[0-9]',1,2)`。该样例得到 `5`。

## regexp_like

判断是否匹配正则。

- `regexp_like(string text, pattern text [, flags text ]) → boolean`

目录重载（参数 → 返回）

- `regexp_like(text, text) → boolean`
- `regexp_like(text, text, text) → boolean`

例如 `regexp_like('Q2','^q','i')`。该样例得到 `t`。

## regexp_match

取匹配的捕获组 text[]。前者取首个，后者返回集合并支持 g 标志。

- `regexp_match(string text, pattern text [, flags text ]) → text[]`

目录重载（参数 → 返回）

- `regexp_match(text, text) → text[]`
- `regexp_match(text, text, text) → text[]`

例如 `regexp_match('A4-B2','([0-9])')`。该样例得到 `{4}`。

## regexp_matches

取匹配的捕获组 text[]。前者取首个，后者返回集合并支持 g 标志。

- `regexp_matches(string text, pattern text [, flags text ]) → setof text[]`

目录重载（参数 → 返回）

- `regexp_matches(text, text) → SETOF text[]`
- `regexp_matches(text, text, text) → SETOF text[]`

例如 `regexp_matches('A4-B2','([0-9])')`。该样例得到 `{4}`。

## regexp_replace

用替换串改写匹配项。g 标志替换所有匹配。

- `regexp_replace(string text, pattern text, replacement text [, start integer ] [, flags text ]) → text`
- `regexp_replace(string text, pattern text, replacement text, start integer, N integer [, flags text ]) → text`

目录重载（参数 → 返回）

- `regexp_replace(text, text, text) → text`
- `regexp_replace(text, text, text, integer) → text`
- `regexp_replace(text, text, text, integer, integer) → text`
- `regexp_replace(text, text, text, integer, integer, text) → text`
- `regexp_replace(text, text, text, text) → text`

例如 `regexp_replace('A4-B2','[0-9]','x','g')`。该样例得到 `Ax-Bx`。

## regexp_split_to_array

regexp_split_to_array / regexp_split_to_table，按正则分割，分别返回数组或多行。

- `regexp_split_to_array(string text, pattern text [, flags text ]) → text[]`

目录重载（参数 → 返回）

- `regexp_split_to_array(text, text) → text[]`
- `regexp_split_to_array(text, text, text) → text[]`

例如 `regexp_split_to_array('north / south',' */ *')`。该样例得到 `{north,south}`。

## regexp_split_to_table

regexp_split_to_array / regexp_split_to_table，按正则分割，分别返回数组或多行。

- `regexp_split_to_table(string text, pattern text [, flags text ]) → setof text`

目录重载（参数 → 返回）

- `regexp_split_to_table(text, text) → SETOF text`
- `regexp_split_to_table(text, text, text) → SETOF text`

例如 `regexp_split_to_table('north / south',' */ *')`。该样例得到 `north、south`。

## regexp_substr

取第 N 次匹配的文本或指定捕获组。找不到时返回 NULL。

- `regexp_substr(string text, pattern text [, start integer [, N integer [, flags text [, subexpr integer ] ] ] ]) → text`

目录重载（参数 → 返回）

- `regexp_substr(text, text) → text`
- `regexp_substr(text, text, integer) → text`
- `regexp_substr(text, text, integer, integer) → text`
- `regexp_substr(text, text, integer, integer, text) → text`
- `regexp_substr(text, text, integer, integer, text, integer) → text`

例如 `regexp_substr('A4-B2','[0-9]',1,2)`。该样例得到 `2`。

## repeat

repeat / replace / reverse，分别重复文本、替换所有字面子串、倒转字符顺序。

- `repeat(string text, number integer) → text`

目录重载（参数 → 返回）

- `repeat(text, integer) → text`

例如 `repeat('ab',3)`。该样例得到 `ababab`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-string.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
