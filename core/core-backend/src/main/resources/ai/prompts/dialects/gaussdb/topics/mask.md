# GaussDB 字段脱敏

> 隐藏手机号、银行卡号或邮件地址中的字符时读。

例如 `basicemailmasking('guest@example.org','*')` 生成脱敏后的文本。输出仍依实例中的函数和参数定义。

### alldigitsmasking

- `alldigitsmasking(col text, letter char default '0')` → text。

### basicemailmasking

- `basicemailmasking(col text, letter char default 'x')` → text。

### creditcardmasking

- `creditcardmasking(col text, letter char default 'x')` → text。

### fullemailmasking

- `fullemailmasking(col text, letter char default 'x')` → text。

### randommasking

- `randommasking(col text)` → text。

### regexpmasking

- `regexpmasking(col text, reg text, replace_text text, pos INTEGER default 0, reg_len INTEGER default -1)` → text。

### shufflemasking

- `shufflemasking(col text)` → text。
