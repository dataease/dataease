# financial-functions · financialInternalRateOfReturn 至 financialNetPresentValueExtended

> 在 ClickHouse 查 financial-functions 的参数、写法或返回结果时读。

### financialInternalRateOfReturn

`financialInternalRateOfReturn(cashflows[, guess])`

适用于 25.7.0 起。返回内部收益率；如果计算无法收敛、输入数组为空或只有一个元素、所有现金流都为零，或发生其他计算错误，则返回 NaN。Float64

示例 `SELECT financialInternalRateOfReturn([-100, 39, 59, 55, 20])`

### financialInternalRateOfReturnExtended

`financialInternalRateOfReturnExtended(cashflow, date [, guess, daycount])`

适用于 25.7.0 起。返回 XIRR 值。若无法完成计算，则返回 NaN。Float64

示例 `SELECT financialInternalRateOfReturnExtended([-10000, 5750, 4250, 3250], [toDate('2020-01-01'), toDate('2020-03-01'), toDate('2020-10-30'), toDate('2021-02-15')])`

### financialNetPresentValue

`financialNetPresentValue(rate, cashflows[, start_from_zero])`

适用于 25.7.0 起。返回 Float64 类型的净现值。Float64

示例 `SELECT financialNetPresentValue(0.08, [-40000., 5000., 8000., 12000., 30000.])`

### financialNetPresentValueExtended

`financialNetPresentValueExtended(rate, cashflows, dates[, daycount])`

适用于 25.7.0 起。以 Float64 类型返回净现值。Float64

示例 `SELECT financialNetPresentValueExtended(0.1, [-10000., 5750., 4250., 3250.], [toDate('2020-01-01'), toDate('2020-03-01'), toDate('2020-10-30'), toDate('2021-02-15')])`
