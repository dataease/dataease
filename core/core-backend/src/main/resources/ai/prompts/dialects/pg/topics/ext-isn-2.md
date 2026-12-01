# isn · 商品及出版物编号 · = 至 >=

> 目标库启用了 isn，需要商品及出版物编号时读。

需要在本数据库启用 isn 1.2，并可解析扩展所在模式。isbn/isbn13、ismn/ismn13、issn/issn13、ean13 与 upc 解析、验证并转换编号。输入需符合长度及校验码。isn_weak() 可查询弱校验设置，设置重载会修改会话。

例如 `SELECT is_valid('9780306406157'::isbn13)`。结果为true。

## =

- `ean13 = ean13 → boolean`　相等。
- `ean13 = isbn13 → boolean`　相等。
- `ean13 = ismn13 → boolean`　相等。
- `ean13 = issn13 → boolean`　相等。
- `ean13 = isbn → boolean`　相等。
- `ean13 = ismn → boolean`　相等。
- `ean13 = issn → boolean`　相等。
- `ean13 = upc → boolean`　相等。
- `isbn13 = ean13 → boolean`　相等。
- `isbn13 = isbn13 → boolean`　相等。
- `isbn13 = isbn → boolean`　相等。
- `ismn13 = ean13 → boolean`　相等。
- `ismn13 = ismn13 → boolean`　相等。
- `ismn13 = ismn → boolean`　相等。
- `issn13 = ean13 → boolean`　相等。
- `issn13 = issn13 → boolean`　相等。
- `issn13 = issn → boolean`　相等。
- `isbn = ean13 → boolean`　相等。
- `isbn = isbn13 → boolean`　相等。
- `isbn = isbn → boolean`　相等。
- `ismn = ean13 → boolean`　相等。
- `ismn = ismn13 → boolean`　相等。
- `ismn = ismn → boolean`　相等。
- `issn = ean13 → boolean`　相等。
- `issn = issn13 → boolean`　相等。
- `issn = issn → boolean`　相等。
- `upc = ean13 → boolean`　相等。
- `upc = upc → boolean`　相等。

例如 `SELECT '9780306406157'::ean13 = '9780306406157'::ean13` 得到 `t`。

## >

- `ean13 > ean13 → boolean`　大于。
- `ean13 > isbn13 → boolean`　大于。
- `ean13 > ismn13 → boolean`　大于。
- `ean13 > issn13 → boolean`　大于。
- `ean13 > isbn → boolean`　大于。
- `ean13 > ismn → boolean`　大于。
- `ean13 > issn → boolean`　大于。
- `ean13 > upc → boolean`　大于。
- `isbn13 > ean13 → boolean`　大于。
- `isbn13 > isbn13 → boolean`　大于。
- `isbn13 > isbn → boolean`　大于。
- `ismn13 > ean13 → boolean`　大于。
- `ismn13 > ismn13 → boolean`　大于。
- `ismn13 > ismn → boolean`　大于。
- `issn13 > ean13 → boolean`　大于。
- `issn13 > issn13 → boolean`　大于。
- `issn13 > issn → boolean`　大于。
- `isbn > ean13 → boolean`　大于。
- `isbn > isbn13 → boolean`　大于。
- `isbn > isbn → boolean`　大于。
- `ismn > ean13 → boolean`　大于。
- `ismn > ismn13 → boolean`　大于。
- `ismn > ismn → boolean`　大于。
- `issn > ean13 → boolean`　大于。
- `issn > issn13 → boolean`　大于。
- `issn > issn → boolean`　大于。
- `upc > ean13 → boolean`　大于。
- `upc > upc → boolean`　大于。

例如 `SELECT '9780306406157'::ean13 > '9780306406157'::ean13` 得到 `f`。

## >=

- `ean13 >= ean13 → boolean`　大于等于。
- `ean13 >= isbn13 → boolean`　大于等于。
- `ean13 >= ismn13 → boolean`　大于等于。
- `ean13 >= issn13 → boolean`　大于等于。
- `ean13 >= isbn → boolean`　大于等于。
- `ean13 >= ismn → boolean`　大于等于。
- `ean13 >= issn → boolean`　大于等于。
- `ean13 >= upc → boolean`　大于等于。
- `isbn13 >= ean13 → boolean`　大于等于。
- `isbn13 >= isbn13 → boolean`　大于等于。
- `isbn13 >= isbn → boolean`　大于等于。
- `ismn13 >= ean13 → boolean`　大于等于。
- `ismn13 >= ismn13 → boolean`　大于等于。
- `ismn13 >= ismn → boolean`　大于等于。
- `issn13 >= ean13 → boolean`　大于等于。
- `issn13 >= issn13 → boolean`　大于等于。
- `issn13 >= issn → boolean`　大于等于。
- `isbn >= ean13 → boolean`　大于等于。
- `isbn >= isbn13 → boolean`　大于等于。
- `isbn >= isbn → boolean`　大于等于。
- `ismn >= ean13 → boolean`　大于等于。
- `ismn >= ismn13 → boolean`　大于等于。
- `ismn >= ismn → boolean`　大于等于。
- `issn >= ean13 → boolean`　大于等于。
- `issn >= issn13 → boolean`　大于等于。
- `issn >= issn → boolean`　大于等于。
- `upc >= ean13 → boolean`　大于等于。
- `upc >= upc → boolean`　大于等于。

例如 `SELECT '9780306406157'::ean13 >= '9780306406157'::ean13` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/isn.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/isn)
