import { readFileSync } from 'node:fs'
import ts from '../../../../core/core-frontend/node_modules/typescript/lib/typescript.js'

const frontend = new URL('../../../../core/core-frontend/src/', import.meta.url)
const read = path => readFileSync(new URL(path, frontend), 'utf8')
const compile = source =>
  ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022
    }
  }).outputText
const extract = (source, name) => {
  const ast = ts.createSourceFile('fixture.ts', source, ts.ScriptTarget.Latest, true)
  return ast.statements
    .find(
      node =>
        (ts.isFunctionDeclaration(node) && node.name?.text === name) ||
        (ts.isVariableStatement(node) &&
          node.declarationList.declarations.some(
            declaration => declaration.name.getText(ast) === name
          ))
    )
    .getText(ast)
}
const withoutImports = source => {
  const ast = ts.createSourceFile('fixture.ts', source, ts.ScriptTarget.Latest, true)
  return ast.statements
    .filter(node => !ts.isImportDeclaration(node))
    .map(node => node.getText(ast))
    .join('\n')
}
const transSource = process.env.REPORT_FILTER_BASELINE
  ? readFileSync(process.env.REPORT_FILTER_BASELINE, 'utf8')
  : read('utils/CanvasInfoTransUtils.ts')
const canvasSource = process.env.REPORT_CANVAS_BASELINE
  ? readFileSync(process.env.REPORT_CANVAS_BASELINE, 'utf8')
  : read('utils/canvasUtils.ts')

// Run production conversion, canvas adaptation and filter generation in a browser.
// Store/API boundaries are isolated; no product server or delivery channel is used.
export const browserScript = `
${readFileSync(
  new URL(
    '../../../../core/core-frontend/node_modules/vue/dist/vue.global.prod.js',
    import.meta.url
  ),
  'utf8'
)};
${readFileSync(
  new URL('../../../../core/core-frontend/node_modules/dayjs/dayjs.min.js', import.meta.url),
  'utf8'
)}
(() => {
  const exports = {};
  const deepCopy = (() => { const exports = {}; ${compile(
    extract(read('utils/utils.ts'), 'deepCopy')
  )}; return exports.deepCopy })();
  const trans = (() => { const exports = {}; ${compile(
    withoutImports(transSource)
  )}; return exports })();
  const mergeReportFilterWithLive = trans.mergeReportFilterWithLive;
  const fixedTime = (() => { const exports = {}; const require = () => ({default: window.dayjs}); ${compile(
    read('custom-component/v-query/fixed-time-value.ts')
  )}; return exports })();
  const query = (() => {
    const exports = {};
    const require = name => {
      if (name === 'dayjs') return {default: window.dayjs};
      if (name === 'pinia') return {storeToRefs: () => ({})};
      if (name.endsWith('/dvMain')) return {dvMainStoreWithOut: () => ({canvasAttachInfo: {}})};
      if (name.endsWith('/fixed-time-value')) return fixedTime;
      return new Proxy({}, {get: (_, key) => () => {throw new Error('Unexpected fixture dependency: ' + name + '.' + String(key))}});
    };
    ${compile(read('hooks/web/useFilter.ts'))};
    return exports;
  })();
  const MULTI_DIMENSIONAL = {}, BASE_CAROUSEL = {}, BASE_EVENTS = {jump: {}}, COMMON_TAB_TITLE_BACKGROUND = {};
  const isNumber = value => typeof value === 'number' && !isNaN(value);
  ${compile(extract(canvasSource, 'historyItemAdaptor'))}
  const component = filter => ({
    component: 'VQuery', id: 'query', propValue: [deepCopy(filter)],
    style: {}, commonBackground: {}, events: {checked: true, type: 'displayChange', jump: {}}
  });
  window.reportFixture = {
    merge: mergeReportFilterWithLive,
    component,
    edit: (items, snapshots) => trans.default({componentData: JSON.stringify(items), reportFilterInfo: snapshots}),
    adapt(items, snapshots, source = 'report') {
      const result = deepCopy(items);
      result.forEach(item => historyItemAdaptor(item, snapshots, {source}, 3, {type: 'dashboard'}));
      return result;
    },
    async mount(item, charts) {
      const host = document.createElement('div');
      document.body.append(host);
      const app = Vue.createApp({setup() {
        const element = Vue.ref(item);
        const datasetFieldList = {value: charts};
        const dvMainStore = {mobileInPc: false};
        const isMobile = () => false;
        ${compile(
          extract(
            read('custom-component/v-query/Component.vue').match(
              /<script[^>]*>([\s\S]*?)<\/script>/
            )[1],
            'updateQueryCriteria'
          )
        )}
        Vue.onMounted(updateQueryCriteria);
        return () => null;
      }});
      try {
        app.mount(host);
        await Vue.nextTick();
        return item;
      } finally {
        app.unmount();
        host.remove();
      }
    },
    filters(item, chart) {
      const result = [];
      query.searchQuery([item], result, chart, true);
      return result;
    }
  };
})();
`
