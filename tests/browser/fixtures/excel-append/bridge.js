export const previewAppend = async () => {
  const res = await fetch("/fixture-preview");
  return res.ok ? res.json() : { code: 500 };
};

const messages = {
  "data_source.append_data": "追加数据",
  "data_source.append_file_label": "上传 Excel 文件",
  "data_source.reupload": "重新上传",
  "data_source.append_data_preview": "数据预览",
  "data_source.append_field_mapping": "字段匹配",
  "data_source.append_target_table": "追加至：",
  "data_source.append_source_sheet": "上传Excel文件",
  "data_source.append_source_sheet_missing": "没有匹配到合适的Excel文件Sheet页",
  "data_source.append_handle_diff": "处理差异",
  "data_source.append_missing_hint":
    "{missing} 个字段未匹配，{news} 个新增字段将忽略",
  "data_source.append_sheet_skipped_hint": "本 Sheet 页不追加数据。",
  "data_source.append_no_data": "没有可追加的数据",
  "data_source.append_nothing": "暂无可追加内容",
  "data_source.append_field_count": "已有 {count} 个字段",
  "data_source.append_row_count": "本次 {rows} 行",
  "data_source.append_target_field": "目标字段",
  "data_source.append_field_type": "字段类型",
  "data_source.append_source_column": "来源字段",
  "data_source.append_match_result": "匹配结果",
  "data_source.append_unmatched": "未匹配",
  "data_source.append_select_source": "选择来源字段",
  "data_source.append_same_match": "匹配一致",
  "data_source.append_confirmed_mapping": "已确认",
  "data_source.append_scroll_sheet_tabs_left": "向左滚动 Sheet 页签",
  "data_source.append_scroll_sheet_tabs_right": "向右滚动 Sheet 页签",
};

export const useI18n = () => ({ t: (key) => messages[key] || key });
export const validateAppend = async () => ({ code: 500 });
export const confirmAppend = async () => ({ code: 500 });
