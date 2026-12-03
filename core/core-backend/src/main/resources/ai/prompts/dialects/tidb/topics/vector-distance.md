# TiDB 向量距离、维数与相似度排名

> 对比向量、计算欧氏或余弦距离、把文本转为向量、按相似度取前 K 项时读。

自建 TiDB 8.4 起提供向量，8.5 LTS 的这组函数处于公开预览。VECTOR[(D)] 元素用单精度浮点，单向量上限为 16383 维，带 D 的列约束长度。距离函数需要等维输入。VEC_FROM_TEXT(s) 从方括号包围的数字列表构造向量，VEC_AS_TEXT(v) 序列化为文本，VEC_DIMS(v) 返回整数维数。用字符串中转 JSON 和向量。

- `VEC_L2_DISTANCE(a,b)` 为欧氏距离，`VEC_L1_DISTANCE(a,b)` 为各坐标差的绝对值之和。
- `VEC_COSINE_DISTANCE(a,b)` 是 1 减余弦相似度，数值越小方向越相近。
  正交单位向量的距离是 1。零向量的方向未定义，v8.5.3 返回 NULL；排名前应排除零向量和缺失值。要展示相似度，用 1 减距离。
- 异维向量不能直接比较。v8.5.3 执行 `VEC_L2_DISTANCE('[1]','[1,0]')` 会报维数不匹配。
  原生距离函数可先在数据集 SQL 中产生数值列，供计算字段绑定。
- `VEC_NEGATIVE_INNER_PRODUCT(a,b)` 返回负点积，按升序相当于按内积降序。以上距离以及 `VEC_L2_NORM(v)` 返回浮点数，后者是单向量的欧氏范数。
- `a + b`、`a - b` 等维逐元素计算。比较、排序、IN、BETWEEN、CASE、COUNT、MIN、MAX 也可用向量，排序按元素字典序。最近邻需要按距离排序。

~~~sql
WITH v AS (SELECT VEC_FROM_TEXT('[3,4]') AS a, VEC_FROM_TEXT('[0,4]') AS b)
SELECT VEC_DIMS(a), VEC_L2_DISTANCE(a,b), VEC_L1_DISTANCE(a,b),
       VEC_NEGATIVE_INNER_PRODUCT(a,b), VEC_L2_NORM(a) FROM v
~~~

应得到 2、3、3、-16、5。普通距离计算可扫描表。近似 Top K 需要预先部署带 TiFlash 副本且索引可用的定维向量列，ORDER BY 与索引采用相同的 COSINE 或 L2 度量并加 LIMIT，例如 `ORDER BY VEC_COSINE_DISTANCE(embedding,'[1,0]') LIMIT 5`。L1 和负点积走普通计算。
