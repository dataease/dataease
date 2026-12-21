// 夹具只替换网络、缓存、消息与路由边界；数据源抽屉、表单和远程 Excel 详情均为真实组件。
const listeners = new Map();
const log = { toast: [], confirm: [] };
window.__dsFixture = window.__dsFixture || {};
window.__dsFixture.log = log;
window.__dsFixture.emitted = window.__dsFixture.emitted || [];

export const useEmitt = () => ({
  emitter: {
    on(name, fn) {
      if (!listeners.has(name)) listeners.set(name, new Set());
      listeners.get(name).add(fn);
    },
    off(name, fn) {
      listeners.get(name)?.delete(fn);
    },
    emit(name, payload) {
      if (window.__dsFixture && window.__dsFixture.log)
        window.__dsFixture.log.emitted.push(name);
      log.emitted.push(name);
      listeners.get(name)?.forEach((fn) => fn(payload));
    },
  },
});

const messages = {
  "data_source.want_to_exit": "当前的更改尚未保存,确定退出吗?",
  "data_source.create_data_source": "创建数据源",
  "datasource.modify": "修改",
  "data_source.copy_data_source": "复制数据源",
  "data_source.source_configuration_information": "数据源配置信息",
  "data_source.data_update_settings": "数据更新设置",
  "datasource.basic_info": "基本信息",
  "data_source.data_source_name": "数据源名称",
  "data_source.data_source_name_de": "请输入数据源名称",
  "datasource.remote_excel_url": "远程地址",
  "datasource.remote_excel_url_placeholder": "请输入远程地址",
  "datasource.username": "用户名",
  "datasource.please_input_user_name": "请输入用户名",
  "datasource.password": "密码",
  "common.inputText": "请输入",
  "common.empty": "，",
  "datasource.smb_domain": "SMB 域",
  "datasource.smb_domain_placeholder": "请输入 SMB 域",
  "datasource.update_type": "更新方式",
  "data_source.append_data": "追加数据",
  "data_source.replace_data": "替换数据",
  "datasource.load_data": "加载数据",
  "chart.data_preview": "数据预览",
  "data_source.append_field_mapping": "字段匹配",
  "data_source.append_handle_diff": "处理差异",
  "data_source.append_source_sheet": "来源 Sheet",
  "data_source.append_target_table": "追加至：",
  "data_source.append_select_sheet": "请选择来源 Sheet",
  "data_source.append_source_sheet_none": "无",
  "data_source.append_source_sheet_missing":
    "没有匹配到合适的 Excel 文件 Sheet 页",
  "data_source.append_sheet_skipped_hint": "本 Sheet 页不追加数据。",
  "data_source.append_duplicate_source": "存在重复的来源字段",
  "data_source.append_missing_hint": "{missing} 个字段未匹配",
  "data_source.append_new_columns_ignored": "{columns} 将忽略",
  "data_source.append_target_field": "目标字段",
  "data_source.append_source_column": "来源字段",
  "data_source.append_match_result": "匹配结果",
  "data_source.append_unmatched": "未匹配",
  "data_source.append_select_source": "选择来源字段",
  "data_source.append_same_match": "匹配一致",
  "data_source.append_confirmed_mapping": "已确认",
  "datasource.sync_rate": "同步频率",
  "data_source.update_now": "立即执行",
  "datasource.cron_config": "表达式设定",
  "datasource.simple_cron": "简单设定",
  "auth.set_rules": "规则",
  "common.every": "每",
  "common.minute": "分钟",
  "common.hour": "小时",
  "common.day": "天",
  "data_source.update_once": "执行一次",
  "datasource.start_time": "开始时间",
  "datasource.end_time": "结束时间",
  "common.sure": "确定",
  "common.cancel": "取消",
  "common.prev": "上一步",
  "common.next": "下一步",
  "common.save": "保存",
  "common.confirm": "确定",
  "dataset.confirm": "确认",
  "datasource.select_type": "请选择数据源类型",
  "datasource.file_not_empty": "文件不能为空",
  "datasource.api_field_not_empty": "未选择字段",
  "datasource.primary_key_length": "主键长度不能为空 ",
  "dataset.ple_select_excel": "请选择 Excel 页签",
  "data_source.verification_successful": "校验成功",
  "data_source.verification_failed": "校验失败",
  "datasource.validate_success": "校验通过",
  "datasource.input_ds_name": "请输入数据源名称",
  "datasource.input_limit_1_64": "长度在 {0} 到 {1} 个字符",
  "datasource.remote_excel_url_empty": "请输入远程地址",
  "datasource.input_name": "请输入名称",
  "datasource.req_completed": "操作成功",
  "data_source.source_saved_successfully": "数据源保存成功",
  "data_source.cannot_be_empty_table": "数据表不能为空",
  "data_source.cannot_be_empty": "不能为空",
  "data_source.to_replace_it": "替换后将清空历史数据",
  "deDataset.replace_the_data": "是否替换数据",
  "datasource.has_same_ds": "已存在相同数据源",
  "commons.save_success": "保存成功",
  "datasource.validate": "校验",
  "dataset.text": "文本",
  "dataset.value": "数值",
  "dataset.float": "浮点",
  "data_set.field_name": "字段名称",
  "data_set.field_type": "字段类型",
  "data_path.set_primary_key": "主键",
  "datasource.field_type": "字段类型",
  "datasource.length": "长度",
  "datasource.set_key": "设置主键",
  "data_source.smb_domain": "SMB 域",
  "data_source.transfer_settings": "传输设置",
  "datasource.expansion": "更多设置",
  "cron.weekday.W": "不支持 W",
  "common.cron_exp": "Cron 表达式",
  "chart.search": "搜索",
  "data_source.recently_created": "最近使用",
  "data_source.all": "全部",
  "deDataset.select_data_source": "选择数据源",
  "data_source.configuration_information": "配置信息",
  "data_source.cannot_be_empty_de": "不能为空",
  "data_source.cannot_be_empty_de_name": "不能为空",
  "data_source.cannot_be_empty_de_pwd": "不能为空",
  "datasource.api_table_title": "API 数据表",
  "data_source.add_data_table": "请添加数据表",
  "datasoource.tips": "提示",
  "components.sure_to_exit": "确定退出吗？",
  "datasource.save_and_continue": "保存并继续",
  "data_set.sure_to_exit": "确定退出吗？",
  "dataset.sure": "确定",
  "datasource.connect_success": "连接成功",
};

export const useI18n = () => ({
  t: (key, args) => {
    let text = messages[key] || key;
    if (Array.isArray(args))
      args.forEach((arg, index) => (text = text.replace(`{${index}}`, arg)));
    if (args && !Array.isArray(args)) {
      Object.entries(args).forEach(
        ([k, v]) => (text = text.replace(`{${k}}`, v))
      );
    }
    return text;
  },
});

const ws = new Map();
export const useCache = () => ({
  wsCache: {
    get: (key) => ws.get(key),
    set: (key, value) => ws.set(key, value),
    delete: (key) => ws.delete(key),
  },
});

export const useAppStoreWithOut = () => ({
  getXpackValid: false,
  getIsIframe: false,
  getTheme: () => ({ theme: "light" }),
});

export const isDesktop = () => false;

// 与真实路由同形的内存路由，不加载 vue-router。
// 含 questions 的数组仅用于识别页面初始化期间意外触发的跳转。
let navigations = 0;
export const useRouter = () => ({
  push: (route) => {
    if (window.__dsFixture) window.__dsFixture.nav = route;
    return Promise.resolve();
  },
  back: () => {},
  replace: () => Promise.resolve(),
});

export const Icon = (_props, { slots }) => slots.default?.();

const ok = (data) => Promise.resolve({ code: 0, data, msg: "success" });
const readBody = (options) => options?.data || {};

// 数据源接口边界：返回固定合成远程 Excel 数据，不写库、不记录保存参数以外内容。
// 与真实 /datasource/get/:id 的 DatasourceDTO 返回一致：configuration 为 JSON 字符串，syncSetting 为对象。
export const getById = (id) => {
  const source = window.__dsFixture.datasource || {
    id,
    name: "fixture",
    type: "ExcelRemote",
  };
  return ok({
    ...source,
    configuration:
      typeof source.configuration === "string"
        ? source.configuration
        : JSON.stringify(source.configuration || {}),
    syncSetting:
      typeof source.syncSetting === "string"
        ? JSON.parse(source.syncSetting)
        : source.syncSetting || {},
  });
};
export const latestUse = () => ok([]);
export const isShowFinishPage = () => ok(false);
export const setShowFinishPage = () => ok(null);
export const listDatasources = () => ok({ data: [] });
export const checkRepeat = () => ok(false);
export const save = () => ok({ id: "fixture-saved" });
export const update = () => ok({ id: "fixture-saved" });
export const validate = () => ok({ type: "fixture", status: "[]" });
export const getAppendRule = () => ok({ version: 1, sheets: [] });
export const previewAppend = () =>
  ok({ fileFingerprint: "fixture", sheets: [] });
export const validateAppend = () => ok({ sheets: [] });
export const validateSourceFile = () => ok({ sheets: [] });
export const saveAppendRule = () => ok(null);
export const confirmAppend = () => ok(null);
export const appendNotifications = () => ok([]);
export const loadRemoteFile = () => ok({ path: "fixture", sheets: [] });
export const uploadFile = () => ok({ path: "fixture" });
export const getSchema = () => ok([]);
export const previewCronNextTimes = () => ok([]);
export const previewData = () => ok({});
export const exportAppendErrors = () => ok(null);
export const listSyncRecord = () => ok({ records: [], total: 0 });
export const getDsTree = () => ok([]);
export const getDatasetTree = () => ok([]);
export const getTableField = () => ok([]);
export const listDatasourceTables = () => ok([]);
export const getTableStatus = () => ok([]);
export const validateById = () => ok({});
export const perDeleteDatasource = () => ok(true);
export const move = () => ok(null);
export const reName = () => ok(null);
export const createFolder = () => ok(null);
export const deleteById = () => ok(null);
export const getHidePwById = () => ok("");
export const getSimpleDs = () => ok([]);
export const checkApiItem = () => ok({});
export const getDeEngine = () => ok([]);
export const supportSetKey = () => ok(false);
export const syncApiTable = () => ok(null);
export const syncApiDs = () => ok(null);

export { Base64 } from "js-base64";

export const fieldType = {
  text: "text",
  value: "value",
  time: "time",
  location: "location",
  url: "url",
};
export const fieldTypeText = fieldType;
export const iconFieldMap = {};
export const iconDatasourceMap = {};
// vue-types 的 shape/arrayOf 返回基于 Function 的构造器，可安全用于 instanceof / typeof 校验。
function FixtureType() {}
FixtureType.def = (value) => ({ type: FixtureType, default: value });
const byShape = () => {
  function T() {}
  T.def = FixtureType.def;
  return T;
};
export const propTypes = {
  string: String,
  bool: Boolean,
  number: Number,
  array: Array,
  object: Object,
  shape: () => byShape(),
  arrayOf: () => byShape(),
};
propTypes.string.def = (value) => ({ type: String, default: value });
propTypes.arrayOf.def = (value) => ({ type: Array, default: value });
propTypes.shape.def = (value) => ({ type: Object, default: value });

export const boolean = Boolean;

export const uuid = {
  v1: () => "fixture-uuid-v1",
  v4: () => "fixture-uuid-v4",
};
export const hasInvalidCronWeekdayW = (value) => /W/i.test(String(value || ""));

export default { boolean };

export const treeSort = (list) => list;
export const filterFreeFolder = (list) => list;
export const getHighlightSegments = () => [];
