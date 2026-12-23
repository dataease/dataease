# String · ASCII 至 || (Concatenation) operator

> 在 Amazon Redshift 查 String 的参数、写法或返回结果时读。

### ASCII

`ASCII(' string ')`

返回 INTEGER。

示例 `SELECT ASCII(NULLIF('',''))`

### BPCHARCMP

`BPCHARCMP( string1 , string2 )`

返回 INTEGER。

示例 `SELECT userid, firstname, lastname, BPCHARCMP(firstname, lastname) FROM users ORDER BY 1, 2, 3, 4 LIMIT 10`

### BTRIM

`BTRIM( string [, trim_chars ] )`

返回 VARCHAR。

示例 `SELECT ' abc ' as untrim, btrim(' abc ') as trim`

### CHARINDEX

`CHARINDEX( substring , string )`

返回 INTEGER。

示例 `SELECT CHARINDEX('fish', 'dog')`

### CHR

`CHR( number )`

返回 CHAR。

示例 `SELECT CHR(0)`

### COLLATE

`COLLATE( string , 'case_sensitive' | 'cs' | 'case_insensitive' | 'ci' );`

返回类型随输入或重载变化（VARCHAR, CHAR, SUPER）。

示例 `SELECT * FROM T WHERE COLLATE(col1, 'case_insensitive') = 'john'`

### CONCAT

`CONCAT ( expression1 , expression2 )`

示例 `SELECT CONCAT('December 25, ', '2008')`

### CRC32

`CRC32( string )`

示例 `SELECT CRC32('Amazon Redshift')`

### DIFFERENCE

`DIFFERENCE( string1 , string2 )`

返回 INTEGER。

示例 `SELECT DIFFERENCE('Amazon', '')`

### INITCAP

`INITCAP( string )`

返回 VARCHAR。

示例 `SELECT catid, catdesc, INITCAP(catdesc) FROM category ORDER BY 1, 2, 3`

### LEFT and RIGHT functions

`LEFT( string , integer ) RIGHT( string , integer )`

返回 VARCHAR。

示例 `SELECT eventid, eventname, LEFT(eventname,5) AS left_5, RIGHT(eventname,5) AS right_5 FROM event WHERE eventid BETWEEN 1000 AND 1005 ORDER BY 1`

### LEN

`LEN( expression )`

返回 INTEGER。

示例 `SELECT OCTET_LENGTH('français'), LEN('français')`

### LOWER

`LOWER( string )`

结果沿用传入的 CHAR 或 VARCHAR 字符类型。

示例 `SELECT catname, LOWER(catname) FROM category ORDER BY 1,2`

### LPAD and RPAD functions

`LPAD( string1 , length , [ string2 ])`

返回 VARCHAR。

示例 `SELECT LPAD(eventname, 20) FROM event WHERE eventid BETWEEN 1 AND 5 ORDER BY 1`

### LTRIM

`LTRIM( string [, trim_chars ] )`

示例 `SELECT listid, listtime, ltrim(listtime, '2008-') from listing order by 1, 2, 3 limit 10`

### OCTETINDEX

`OCTETINDEX( substring , string )`

返回 INTEGER。

示例 `SELECT OCTETINDEX('q', 'Amazon Redshift')`

### OCTET_LENGTH

`OCTET_LENGTH( expression )`

返回 INTEGER。

示例 `SELECT OCTET_LENGTH(CAST('francais ' AS CHAR(15))) AS octet_length_char, OCTET_LENGTH(CAST('francais ' AS VARCHAR(15))) AS octet_length_varchar`

### POSITION

`POSITION( substring IN string )`

返回 INTEGER。

示例 `SELECT POSITION('fish' IN 'dog')`

### QUOTE_IDENT

`QUOTE_IDENT( string )`

示例 `SELECT QUOTE_IDENT('"CAT"')`

### QUOTE_LITERAL

`QUOTE_LITERAL( string )`

返回用单引号包裹并正确转义的字符串。

示例 `SELECT QUOTE_LITERAL('''CAT''')`

### REGEXP_COUNT

`REGEXP_COUNT( source_string , pattern [, position [, parameters ] ] )`

返回 INTEGER。

示例 `SELECT REGEXP_COUNT('abcdefghijklmnopqrstuvwxyz', '[a-z]{3}')`

### REGEXP_INSTR

`REGEXP_INSTR( source_string , pattern [, position [, occurrence ] [, option [, parameters ] ] ] ] )`

返回 INTEGER。

示例 `SELECT venuename, REGEXP_INSTR(venuename,'[cC]ent(er|re)$') FROM venue WHERE REGEXP_INSTR(venuename,'[cC]ent(er|re)$') > 0 ORDER BY venueid LIMIT 4`

### REGEXP_REPLACE

`REGEXP_REPLACE( source_string , pattern [, replace_string [ , position [, parameters ] ] ] )`

返回 VARCHAR。

示例 `SELECT REGEXP_REPLACE('the fox', 'FOX', 'quick brown fox', 1, 'i')`

### REGEXP_SUBSTR

`REGEXP_SUBSTR( source_string , pattern [, position [, occurrence [, parameters ] ] ] )`

返回 VARCHAR。

示例 `SELECT regexp_substr('the fox', 'FOX', 1, 1, 'i')`

### REPEAT

`REPEAT( string , integer )`

返回 VARCHAR。

示例 `SELECT catid, REPEAT(catid,3) FROM category ORDER BY 1,2`

### REPLACE

`REPLACE( string , old_chars , new_chars )`

示例 `SELECT catid, catgroup, REPLACE(catgroup, 'Shows', 'Theatre') FROM category ORDER BY 1,2,3`

### REVERSE

`REVERSE( expression )`

返回 VARCHAR。

示例 `SELECT DISTINCT city AS cityname, REVERSE(cityname) FROM users ORDER BY city LIMIT 5`

### RTRIM

`RTRIM( string , trim_chars )`

示例 `SELECT ' abc ' as untrim, rtrim(' abc ') as trim`

### SOUNDEX

`SOUNDEX( string )`

返回 VARCHAR(4)。

示例 `SELECT SOUNDEX('AWS Amazon')`

### SPLIT_PART

`SPLIT_PART( string , delimiter , position )`

示例 `SELECT split_part('abc$def$ghi','$',2)`

### STRPOS

`STRPOS( string , substring )`

返回 INTEGER。

示例 `SELECT STRPOS('dogfish', 'fist')`

### STRTOL

`STRTOL( num_string , base )`

示例 `SELECT STRTOL('0xf',16)`

### SUBSTRING

`SUBSTRING( character_string FROM start_position [ FOR number_characters ] )`

示例 `SELECT substring('caterpillar',6,4)`

### TRANSLATE

`TRANSLATE( expression , characters_to_replace , characters_to_substitute )`

返回 VARCHAR。

示例 `SELECT TRANSLATE('mint tea', 'inea', 'osin')`

### TRIM

`TRIM( [ BOTH | LEADING | TRAILING ] [ trim_chars FROM ] string )`

返回类型随输入或重载变化（VARCHAR, CHAR）。

示例 `SELECT TRIM(' dog ')`

### UPPER

`UPPER( string )`

返回 VARCHAR。

示例 `SELECT catname, UPPER(catname) FROM category ORDER BY 1,2`

### || (Concatenation) operator

`expression1 || expression2`
