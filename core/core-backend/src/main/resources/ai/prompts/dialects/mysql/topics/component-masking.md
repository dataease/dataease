# 可选组件的数据掩码、测试数据与词典

> 数据库装有企业版 Data Masking，需要对查询输出脱敏、替换词条或生成合成测试值时读。

Enterprise Edition 的旧插件始于 8.0.13，组件始于 8.0.33。下列函数须在目标实例已注册。同名插件/组件的可选参数、
返回编码和错误处理不同。查询结果只展示脱敏文本。样例用合成数据。

- `mask_inner(s,left_keep,right_keep[,ch])` 掩盖中间，
  `mask_outer(s,left_hide,right_hide[,ch])` 掩盖两端，返回字符串。
  `mask_inner('ABCDEFGHI',2,2,'*')` 得 'AB*****HI'，同参数的 outer 得 '**CDEFG**'。
- 组件 `mask_pan(s[,ch])` 保留末四位、`mask_pan_relaxed(s)` 保留前六和末四位。`mask_ssn(s[,ch])`、
  `mask_canada_sin(s[,ch])`、`mask_uk_nin(s[,ch])`、`mask_iban(s[,ch])`、
  `mask_uuid(s[,ch])` 按各自格式替换敏感字符。例 `mask_uuid(gen_rnd_uuid())` 对合成 UUID
  返回保留格式的掩码文本。先确认输入长度/格式。旧插件的 mask_pan、mask_pan_relaxed、mask_ssn 接收单一文本参数。
  组件扩展了部分函数的自选掩码。
- `gen_range(lo,hi)` 生成闭区间整数，如 gen_range(2,2) 为 2。`gen_rnd_email()` 生成测试地址，
  组件也允许指定名字长度、姓氏长度、域名。`gen_rnd_pan([size])` 返回符合约束的合成卡号文本。`gen_rnd_us_phone()`、
  `gen_rnd_ssn()`、`gen_rnd_canada_sin()`、`gen_rnd_uk_nin()`、`gen_rnd_uuid()`、
  `gen_rnd_iban([country,size])` 生成对应格式文本。新增的国家标识、IBAN、UUID 等取决于已安装组件。诸如
  `mask_iban(gen_rnd_iban())` 的组合可用于验证输出格式。
- `gen_dictionary(dict_name)` 从已准备的词典随机取一个文本，`gen_blocklist(s,from_dict,to_dict)`
  命中来源词典时从替换词典取词，否则保留原文本，旧插件曾使用已弃用的 `gen_blacklist` 别名。例
  `gen_blocklist('demo','test_words','aliases')` 仅在这两个词典都存在且可访问时适用。
- `gen_dictionary_load`、`gen_dictionary_drop` 修改旧插件的词典。
  `masking_dictionary_remove`、`masking_dictionary_term_add`、
  `masking_dictionary_term_remove` 修改组件持久化词典。这些入口归管理员维护。

MySQL 8.0.46 · 2026-12-01。
[loadable-function-reference](https://dev.mysql.com/doc/refman/8.0/en/loadable-function-reference.html)
[data-masking](https://dev.mysql.com/doc/refman/8.0/en/data-masking.html)
[data-masking-component-functions](https://dev.mysql.com/doc/refman/8.0/en/data-masking-component-functions.html)
[data-masking-plugin-functions](https://dev.mysql.com/doc/refman/8.0/en/data-masking-plugin-functions.html)
