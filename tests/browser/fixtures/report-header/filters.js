const query = (id, value) => ({
  component: 'VQuery',
  propValue: [
    {
      id,
      name: '地区',
      displayType: '8',
      conditionType: 0,
      defaultConditionValueOperatorF: 'eq',
      defaultConditionValueF: value,
      checkedFields: ['view'],
      checkedFieldsMap: { view: 'region' },
      required: true,
    },
  ],
})
export const canvas = {
  componentData: JSON.stringify([
    query('100', '全部'),
    {
      component: 'DeTabs',
      editableTabsValue: 'sales',
      propValue: [
        { name: 'sales', title: '销售', componentData: [query('101', '华东')] },
        {
          name: 'stock',
          title: '库存',
          componentData: [
            { component: 'Group', propValue: [query('102', '华北')] },
          ],
        },
      ],
    },
  ]),
}
