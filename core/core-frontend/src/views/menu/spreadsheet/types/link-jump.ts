export interface SpreadsheetJumpField {
  id: string | number
  value?: string | number | boolean | null
  timeValue?: string | number | Array<string | number> | null
  linkageDateStyle?: 'H_m_s' | 'M_d'
  linkageDatePattern?: 'date_sub' | 'date_split'
}

export interface SpreadsheetJumpParams {
  sourceDvId: string | number
  sourceViewId: string | number
  sourceFieldId: string | number
  sourceResourceTable?: 'core' | 'snapshot'
  dimensionList: SpreadsheetJumpField[]
  quotaList: SpreadsheetJumpField[]
  customFilter?: unknown
  // 按发布版外参 ID 传值，兼容旧跳转链接用 null 表示没有选值。
  queryParams?: Record<
    string,
    { operator: string; value: unknown[]; treePaths?: string[][] } | null
  >
}

export interface SpreadsheetLinkageFilter {
  fieldId: string
  operator: 'eq' | 'between'
  value: string[]
  dateStyle?: 'H_m_s' | 'M_d'
  datePattern?: 'date_sub' | 'date_split'
}
