# machine-learning-functions · naiveBayesClassifier

> 在 ClickHouse 查 machine-learning-functions 的参数、写法或返回结果时读。

### naiveBayesClassifier

`naiveBayesClassifier(model_name, input_text);`

* 预测的类别 ID，为无符号整数类型。UInt32

示例 `SELECT naiveBayesClassifier('language', 'How are you?')`
