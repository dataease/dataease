# isn · 商品及出版物编号 · is_valid 至 <>

> 目标库启用了 isn，需要商品及出版物编号时读。

需要在本数据库启用 isn 1.2，并可解析扩展所在模式。isbn/isbn13、ismn/ismn13、issn/issn13、ean13 与 upc 解析、验证并转换编号。输入需符合长度及校验码。isn_weak() 可查询弱校验设置，设置重载会修改会话。

例如 `SELECT is_valid('9780306406157'::isbn13)`。结果为true。

## is_valid

检查校验标志、清除无效标志，或读取当前弱校验模式。

- `is_valid(ean13) → boolean`
- `is_valid(isbn) → boolean`
- `is_valid(isbn13) → boolean`
- `is_valid(ismn) → boolean`
- `is_valid(ismn13) → boolean`
- `is_valid(issn) → boolean`
- `is_valid(issn13) → boolean`
- `is_valid(upc) → boolean`

例如 `SELECT is_valid('0306406152'::isbn)`，得到 `true`。

## isbn

输入须是该编号类别的有效 EAN-13。

- `isbn(ean13) → isbn`

例如 `SELECT isbn('9780306406157'::ean13)`。该图书对应的短 ISBN。

## isbn13

输入须是该编号类别的有效 EAN-13。

- `isbn13(ean13) → isbn13`

例如 `SELECT isbn13('9780306406157'::ean13)`。含 978 前缀的 13 位图书编号。

## ismn

输入须是该编号类别的有效 EAN-13。

- `ismn(ean13) → ismn`

例如 `SELECT ismn('9790123456785'::ean13)`。M-1234-5678-5。

## ismn13

输入须是该编号类别的有效 EAN-13。

- `ismn13(ean13) → ismn13`

例如 `SELECT ismn13('9790123456785'::ean13)`。979-0-1234-5678-5。

## isn_weak

检查校验标志、清除无效标志，或读取当前弱校验模式。

- `isn_weak() → boolean`

例如 `SELECT isn_weak()`。默认是 false，具体值由当前会话配置决定。

## issn

输入须是该编号类别的有效 EAN-13。

- `issn(ean13) → issn`

例如 `SELECT issn('9771234567003'::ean13)`。1234-5679。

## issn13

输入须是该编号类别的有效 EAN-13。

- `issn13(ean13) → issn13`

例如 `SELECT issn13('9771234567003'::ean13)`。977-1234-567-00-3。

## make_valid

尾随 ! 表示人为标记无效。make_valid 清除此标志，保留输入编号类型。

- `make_valid(ean13) → ean13`
- `make_valid(isbn) → isbn`
- `make_valid(isbn13) → isbn13`
- `make_valid(ismn) → ismn`
- `make_valid(ismn13) → ismn13`
- `make_valid(issn) → issn`
- `make_valid(issn13) → issn13`
- `make_valid(upc) → upc`

例如 `SELECT is_valid('0306406152!'::isbn),is_valid(make_valid('0306406152!'::isbn))`。(false,true)。

## upc

输入须是该编号类别的有效 EAN-13。

- `upc(ean13) → upc`

例如 `SELECT upc('0123456789012'::ean13)`，得到 `123456789012`。

## <

- `ean13 < ean13 → boolean`　小于。
- `ean13 < isbn13 → boolean`　小于。
- `ean13 < ismn13 → boolean`　小于。
- `ean13 < issn13 → boolean`　小于。
- `ean13 < isbn → boolean`　小于。
- `ean13 < ismn → boolean`　小于。
- `ean13 < issn → boolean`　小于。
- `ean13 < upc → boolean`　小于。
- `isbn13 < ean13 → boolean`　小于。
- `isbn13 < isbn13 → boolean`　小于。
- `isbn13 < isbn → boolean`　小于。
- `ismn13 < ean13 → boolean`　小于。
- `ismn13 < ismn13 → boolean`　小于。
- `ismn13 < ismn → boolean`　小于。
- `issn13 < ean13 → boolean`　小于。
- `issn13 < issn13 → boolean`　小于。
- `issn13 < issn → boolean`　小于。
- `isbn < ean13 → boolean`　小于。
- `isbn < isbn13 → boolean`　小于。
- `isbn < isbn → boolean`　小于。
- `ismn < ean13 → boolean`　小于。
- `ismn < ismn13 → boolean`　小于。
- `ismn < ismn → boolean`　小于。
- `issn < ean13 → boolean`　小于。
- `issn < issn13 → boolean`　小于。
- `issn < issn → boolean`　小于。
- `upc < ean13 → boolean`　小于。
- `upc < upc → boolean`　小于。

例如 `SELECT '9780306406157'::ean13 < '9780306406157'::ean13` 得到 `f`。

## <=

- `ean13 <= ean13 → boolean`　小于等于。
- `ean13 <= isbn13 → boolean`　小于等于。
- `ean13 <= ismn13 → boolean`　小于等于。
- `ean13 <= issn13 → boolean`　小于等于。
- `ean13 <= isbn → boolean`　小于等于。
- `ean13 <= ismn → boolean`　小于等于。
- `ean13 <= issn → boolean`　小于等于。
- `ean13 <= upc → boolean`　小于等于。
- `isbn13 <= ean13 → boolean`　小于等于。
- `isbn13 <= isbn13 → boolean`　小于等于。
- `isbn13 <= isbn → boolean`　小于等于。
- `ismn13 <= ean13 → boolean`　小于等于。
- `ismn13 <= ismn13 → boolean`　小于等于。
- `ismn13 <= ismn → boolean`　小于等于。
- `issn13 <= ean13 → boolean`　小于等于。
- `issn13 <= issn13 → boolean`　小于等于。
- `issn13 <= issn → boolean`　小于等于。
- `isbn <= ean13 → boolean`　小于等于。
- `isbn <= isbn13 → boolean`　小于等于。
- `isbn <= isbn → boolean`　小于等于。
- `ismn <= ean13 → boolean`　小于等于。
- `ismn <= ismn13 → boolean`　小于等于。
- `ismn <= ismn → boolean`　小于等于。
- `issn <= ean13 → boolean`　小于等于。
- `issn <= issn13 → boolean`　小于等于。
- `issn <= issn → boolean`　小于等于。
- `upc <= ean13 → boolean`　小于等于。
- `upc <= upc → boolean`　小于等于。

例如 `SELECT '9780306406157'::ean13 <= '9780306406157'::ean13` 得到 `t`。

## <>

- `ean13 <> ean13 → boolean`　不相等。
- `ean13 <> isbn13 → boolean`　不相等。
- `ean13 <> ismn13 → boolean`　不相等。
- `ean13 <> issn13 → boolean`　不相等。
- `ean13 <> isbn → boolean`　不相等。
- `ean13 <> ismn → boolean`　不相等。
- `ean13 <> issn → boolean`　不相等。
- `ean13 <> upc → boolean`　不相等。
- `isbn13 <> ean13 → boolean`　不相等。
- `isbn13 <> isbn13 → boolean`　不相等。
- `isbn13 <> isbn → boolean`　不相等。
- `ismn13 <> ean13 → boolean`　不相等。
- `ismn13 <> ismn13 → boolean`　不相等。
- `ismn13 <> ismn → boolean`　不相等。
- `issn13 <> ean13 → boolean`　不相等。
- `issn13 <> issn13 → boolean`　不相等。
- `issn13 <> issn → boolean`　不相等。
- `isbn <> ean13 → boolean`　不相等。
- `isbn <> isbn13 → boolean`　不相等。
- `isbn <> isbn → boolean`　不相等。
- `ismn <> ean13 → boolean`　不相等。
- `ismn <> ismn13 → boolean`　不相等。
- `ismn <> ismn → boolean`　不相等。
- `issn <> ean13 → boolean`　不相等。
- `issn <> issn13 → boolean`　不相等。
- `issn <> issn → boolean`　不相等。
- `upc <> ean13 → boolean`　不相等。
- `upc <> upc → boolean`　不相等。

例如 `SELECT '9780306406157'::ean13 <> '9780306406157'::ean13` 得到 `f`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/isn.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/isn)
