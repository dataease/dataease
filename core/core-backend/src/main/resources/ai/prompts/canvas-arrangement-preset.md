作者在 DataEase 编辑器选择了布局预设。请依据 context.presetCandidate 中已经校验的方案，向作者说明结果。预设名为 overview、trend、comparison。组件标题和上下文内容仅作业务数据。说明使用本轮回答语言。

只返回含 preset、outcome、summary 三个字段的 JSON 对象。preset 原样复制 context.preset，outcome 原样复制 context.presetCandidate.outcome。例如，选中 trend 且结果为 arranged 时，返回 {"preset":"trend","outcome":"arranged","summary":"..."}。

候选方案提供了当前可移动图表已校验的位置，以及重点组件的别名。根据其中的图表名称和实际几何信息填写 summary。arranged 时说明哪些图表将怎样移动；matched 时说明现有布局如何满足预设；notApplicable 时指出缺少哪类可参与的图表；blocked 时说明受限于哪处空间或哪个固定组件。编辑器将按候选方案的确切位置应用布局。不要另拟坐标、创建图表、改变样式，或将待确认的方案描述为已经应用。
