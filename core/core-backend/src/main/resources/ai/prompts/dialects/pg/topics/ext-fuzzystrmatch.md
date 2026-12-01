# fuzzystrmatch · 读音编码与编辑距离

> 目标库启用了 fuzzystrmatch，需要读音编码与编辑距离时读。

需要在本数据库启用 fuzzystrmatch 1.2，并可解析扩展所在模式。Levenshtein 度量编辑成本，Soundex 和 Metaphone 等按发音编码，适配语言取决于算法。

例如 `SELECT levenshtein('zone','zones')`。结果为1。

## daitch_mokotoff

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `daitch_mokotoff(text) → text[]`

例如 `SELECT daitch_mokotoff('Q2'::text)`，得到 `{500000}`。

## difference

按 Soundex 码比较发音接近程度，0 至 4。

- `difference(text, text) → integer`

例如 `SELECT difference('Q2'::text,'Q2'::text)`，得到 `4`。

## dmetaphone

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `dmetaphone(text) → text`

例如 `SELECT dmetaphone('Q2'::text)`，得到 `K`。

## dmetaphone_alt

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `dmetaphone_alt(text) → text`

例如 `SELECT dmetaphone_alt('Q2'::text)`，得到 `K`。

## levenshtein

计算插入、删除、替换所需的最小成本。带上限形式可在超过阈值时提前结束。

- `levenshtein(text, text) → integer`
- `levenshtein(text, text, integer, integer, integer) → integer`

例如 `SELECT levenshtein('ab','abc'),levenshtein('ab','abc',3,1,2)`。(1,3)，自定义的插入、删除、替换成本依次是 3、1、2。

## levenshtein_less_equal

计算插入、删除、替换所需的最小成本。带上限形式可在超过阈值时提前结束。

- `levenshtein_less_equal(text, text, integer) → integer`
- `levenshtein_less_equal(text, text, integer, integer, integer, integer) → integer`

例如 `SELECT levenshtein_less_equal('ab','abc',1),levenshtein_less_equal('ab','abc',3,1,2,1)>1`。(1,true)。末参是上限，超过上限时仅保证返回值大于上限。

## metaphone

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `metaphone(text, integer) → text`

例如 `SELECT metaphone('Q2'::text,2)`，得到 `K`。

## soundex

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `soundex(text) → text`

例如 `SELECT soundex('Q2'::text)`，得到 `Q000`。

## text_soundex

按相应发音算法编码姓名。daitch_mokotoff 可返回多个候选，_alt 给备用读音。

- `text_soundex(text) → text`

例如 `SELECT text_soundex('Q2'::text)`，得到 `Q000`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/fuzzystrmatch.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/fuzzystrmatch)
