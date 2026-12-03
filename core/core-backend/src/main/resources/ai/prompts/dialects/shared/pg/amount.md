金额文本可能是空字符串时，先用 NULLIF 处理空串，再按所需精度转换，例如 `CAST(NULLIF(amount_text, '') AS numeric(8,2))`。空串和 SQL NULL 都得到 NULL，'12.345' 得到 12.35。NULLIF 只处理指定的空串，其他非法数字文本仍可能触发转换错误。
