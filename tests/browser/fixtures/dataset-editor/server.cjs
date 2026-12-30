const fs = require("node:fs/promises"),
  path = require("node:path"),
  { createRequire } = require("node:module"),
  { pathToFileURL } = require("node:url");
const frontend = path.resolve(__dirname, "../../../../core/core-frontend"),
  req = createRequire(frontend + "/package.json");
const transportBackend = process.env.DATASET_ASSISTANT_BACKEND;
const formalSql = process.env.DATASET_SQL_ASSISTANT_FIXTURE === "1";
const fsRoot = require("node:fs").realpathSync(frontend);
const aiBridge = path.resolve(__dirname, "../ai-service/bridge.js");
const editorBridge = path.join(__dirname, "sql-assistant.js");
let server, dir, url;
(async () => {
  dir = await fs.realpath(
    await fs.mkdtemp(
      path.join(require("node:os").tmpdir(), "dataset-step-fixture-")
    )
  );
  const bridge = dir + "/bridge.ts";
  await fs.writeFile(
    bridge,
    `
${formalSql ? `export {getPreviewSql} from '${editorBridge}';` : ""}
import {ref} from 'vue';
import zh from '${frontend}/src/locales/zh-CN';
import tw from '${frontend}/src/locales/tw';
import en from '${frontend}/src/locales/en';
const messages = {en, tw}[new URLSearchParams(location.search).get('language')] ?? zh;
export const useI18n=(prefix='')=>({t:(key,args={})=>((prefix?prefix+'.'+key:key).split('.').reduce((v,k)=>v?.[k],messages)||key).replace(/\\{(\\w+)\\}/g,(original,k)=>args[k]??original)});
export const useAppStoreWithOut=()=>({});export const useEmbedded=()=>({});export const useAppearanceStoreWithOut=()=>({});
export const useCache=()=>({wsCache:{get(key){return ${transportBackend ? "({'user.uid':'1','user.token':'writer'})[key]" : "undefined"}},set(){}}});
${transportBackend ? `export {useEmitt} from '${frontend}/src/hooks/web/useEmitt';` : "export const useEmitt=()=>({emitter:{emit(){}}});"}
export const onBeforeRouteLeave=()=>{};
export const useRoute=()=>({query:location.search.includes('create')?{datasourceId:'source',pid:new URLSearchParams(location.search).get('pid')}:{id:'dataset'},params:{}});export const useRouter=()=>({push(value){window.navigations??=[];window.navigations.push(value)}});export const cancelMap={};
const databaseIds = {dataset:'11',folder:'20',source:'11',second:'12',orders:'30',items:'31',orders1:'40',orders2:'41',items1:'42',items2:'43',calc:'44'};
const editorData = value => ${transportBackend ? "JSON.parse(JSON.stringify(value,(key,v)=>['id','pid','datasourceId','datasetTableId'].includes(key) && databaseIds[v] || v))" : "value"};
export const getCSSVariable=()=> '#3370ff';
const field=(id,name,node)=>({id,name,originName:name,description:'字段说明 '+name,type:'VARCHAR',deType:0,deExtractType:0,extField:0,groupType:'d',checked:true,datasetTableId:node,datasourceId:'source'});
const nodes=['orders','items'].map((name,i)=>({currentDs:{id:name,tableName:name,datasourceId:'source',type:'db',info:JSON.stringify({table:name,sql:''})},currentDsFields:[field(name+'1',name+'_id',name),field(name+'2',name+'_name',name)],childrenDs:[],unionToParent:{unionType:'left',unionFields:[]}}));nodes[1].unionToParent={unionType:'inner',unionFields:[{parentField:nodes[0].currentDsFields[0],currentField:nodes[1].currentDsFields[0]}]};
if(location.search.includes('sqlNode')){nodes[1].currentDs.type='sql';nodes[1].currentDs.info=JSON.stringify({table:'items',sql:'c2VsZWN0IDE='});nodes[1].currentDs.sqlVariableDetails=JSON.stringify([{variableName:'amount',type:'LONG',defaultValue:'1'}])}
nodes[0].childrenDs=[nodes[1]];
if(location.search.includes('assistantBlank')) nodes[1].currentDs.info=JSON.stringify({table:'items',sql:''});
if(location.search.includes('singleSql')){nodes.splice(1);nodes[0].childrenDs=[];nodes[0].currentDs.type='sql';nodes[0].currentDs.sqlVariableDetails='[]'}
const calcField=()=>{const f={...field('calc','计算字段','orders'),extField:2,originName:'[orders1]',params:[]};if(location.search.includes('calcAbsent')){delete f.deExtractType}else if(location.search.includes('calcNull')){f.deExtractType=null}return f};export const barInfoApi=async()=>({id:'dataset'});export const getDatasetDetails=async()=>editorData(JSON.parse(sessionStorage.getItem('savedDataset')||'null')||JSON.parse(JSON.stringify({id:'dataset',name:'测试数据集',pid:'0',isCross:location.search.includes('cross=1'),union:[nodes[0]],allFields:[...nodes.flatMap(n=>n.currentDsFields),...(location.search.includes('dependency')?[calcField()]:[])]})));
export const getDatasourceList=async(weight)=>{
  if(weight===2 && location.search.includes('readOnlySource')) {
    return editorData([{id:'second',name:'Warehouse B',type:'mysql',leaf:true}]);
  }
  return editorData(${
      formalSql
        ? JSON.stringify([
            { id: "source", name: "Fixture MySQL", type: "mysql", leaf: true },
            { id: "second", name: "Warehouse B" },
          ])
        : "[]"
    }.map(ds=>ds.id==='source' && location.search.includes('nonMysql')?{...ds,type:'postgresql'}:ds));
};
export const getTables=async()=>(window.fixturePhysicalTables ? Object.keys(window.fixturePhysicalTables) : ['orders','items']).map(tableName=>({tableName,type:'db',datasourceId:'source',name:tableName,...(location.search.includes('sourceSemantics')?{semanticDescription:'源表说明',semanticGrain:'一行订单',semanticConfirmed:true}:{})}));export const singleVal=async()=> 'false';export const enumValueDs=async()=>[];
export const getTableField=async(data)=>{window.fieldRequests??=[];window.fieldRequests.push(data.id);window.fieldRequestDetails??=[];window.fieldRequestDetails.push(data);if(window.fixturePhysicalTables?.[data.tableName])return window.fixturePhysicalTables[data.tableName];if(window.failFields){window.failFields=false;throw Error('synthetic field failure')}if(window.holdFieldRequests){await new Promise(resolve=>{window.pendingFields??=[];window.pendingFields.push(resolve)})}else await new Promise(r=>setTimeout(r,data.id==='orders'?120:10));return ['_id','_name','_extra'].map((suffix,i)=>field('',(['orders','items'].includes(data.id)?data.id:data.tableName||data.id)+suffix,data.id)).map(f=>({...f,...(location.search.includes('sourceSemantics')?{semanticBusinessName:'源字段说明',semanticDescription:'字段业务说明',semanticAliases:'别名',semanticValueReferences:'[{\"value\":\"2\",\"meaning\":\"已完成\"}]',semanticConfirmed:true}:{})}))};
export const getSqlOutputFields = async data => {
  const fields = await getTableField(data);
  const evidence = location.search.includes('draftSql')
    ? {
        columns: fields.map(field => ({
          name: field.originName,
          type: field.type,
          extractedType: field.deExtractType,
        })),
        token: 'fixture-sql-output',
      }
    : undefined;
  return { fields, evidence };
};
export const getFunction=async()=>[{name:'绝对值',func:'ABS(-1)',desc:'绝对值'}];
export const getPreviewData=async(data)=>{window.previewRequests??=[];window.previewRequests.push(JSON.parse(JSON.stringify(data)));await new Promise(r=>setTimeout(r,window.previewDelays?.shift()??(data.union[0].currentDs.id==='orders'?180:20)));window.previewCompleted??=[];window.previewCompleted.push(data.union[0].currentDs.id);return {validation:data.previewFieldId?window.manualPreviewValidation:undefined,data:{fields:data.allFields.map(f=>({...f,dataeaseName:f.id})),data:[Object.fromEntries(data.allFields.map(f=>[f.id,data.union[0].currentDs.tableName+':'+f.name]))]}}};
export const saveDatasetTree=async(data)=>{window.saved=JSON.parse(JSON.stringify(data));sessionStorage.setItem('savedDataset',JSON.stringify(data))};
export const getDatasetCreationFolders=async()=>location.search.includes('noCreationFolder')?[]:editorData([{id:'folder',name:'测试文件夹',children:[]}]);export const getDatasetTree=async()=>[{id:'folder',name:'测试文件夹',children:[]}];
export const createDatasetTree=async(data)=>{window.saved=JSON.parse(JSON.stringify(data));return {...window.saved,id:'created-dataset',allFields:window.saved.allFields.map(({deTypeArr,...field})=>field)}};
export const moveDatasetTree=async()=>undefined;export const renameDatasetTree=async()=>undefined;
`
  );
  await fs.writeFile(
    dir + "/stub.vue",
    `<script setup>defineExpose({clearState(){},initState(){}})</script><template><span/></template>`
  );
  await fs.writeFile(
    dir + "/sql-stub.vue",
    `<script setup>
const props=defineProps({sqlNode:Object});const emit=defineEmits(['save','close']);
const save=()=>{emit('save',{...props.sqlNode,sql:props.sqlNode.sql+' /* edited */',sqlVariableDetails:'[]',changeFlag:true},()=>{});emit('close')}
</script><template><div data-testid="sql-editor">{{ JSON.stringify(sqlNode) }}<button @click="save">保存合成 SQL</button><button @click="emit('close')">关闭合成 SQL</button></div></template>`
  );
  await fs.writeFile(
    dir + "/main.ts",
    `import {createApp} from 'vue';import ElementPlus from 'element-plus-secondary';import 'element-plus-secondary/dist/index.css';import '${frontend}/src/style/index.less';import App from '${frontend}/src/views/pages/visualized/data/dataset/form/index.vue';import {useI18n} from './bridge';history.replaceState({back:null},'');const app=createApp(App);${transportBackend ? `import socket from '${frontend}/src/websocket/index.ts';app.use(socket);` : formalSql ? `import '${__dirname}/session-socket.js';` : ""}app.config.globalProperties.$t=useI18n().t;app.use(ElementPlus,{namespace:'ed'});app.component('Icon',{template:'<span><slot/></span>'});app.mount('#app');`
  );
  await fs.writeFile(
    dir + "/index.html",
    '<style>*{box-sizing:border-box}body{margin:0}</style><div id="app"></div><script type="module" src="/main.ts"></script>'
  );
  if (formalSql) {
    await fs.writeFile(dir + "/assistant-chat.html",
      '<div id="app" style="height:600px"></div><script type="module" src="/assistant-chat.ts"></script>');
    await fs.writeFile(dir + "/assistant-chat.ts",
      `import { createApp } from 'vue'; import ElementPlus from 'element-plus-secondary'; import 'element-plus-secondary/dist/index.css'; import '${frontend}/src/style/index.less'; import Chat from '${__dirname}/AssistantChatFixture.vue'; createApp(Chat).use(ElementPlus,{namespace:'ed'}).mount('#app');`);
  }
  const { createServer } = await import(
    pathToFileURL(req.resolve("vite")).href
  );
  const { default: vue } = await import(
    pathToFileURL(req.resolve("@vitejs/plugin-vue")).href
  );
  const { default: jsx } = await import(
    pathToFileURL(
      req.resolve("@vitejs/plugin-vue-jsx").replace("index.cjs", "index.mjs")
    ).href
  );
  const modules = [
    "@/api/dataset",
    "@/hooks/web/useI18n",
    "@/store/modules/app",
    "@/store/modules/embedded",
    "@/store/modules/appearance",
    "@/hooks/web/useCache",
    "@/hooks/web/useEmitt",
    "@/config/axios/service",
    "@/utils/color",
    "vue-router_2",
  ];
  server = await createServer({
    configFile: false,
    root: dir,
    cacheDir: dir + "/cache",
    css: {
      preprocessorOptions: {
        less: {
          additionalData: `@import "${frontend}/src/style/variable.less";`,
        },
      },
    },
    plugins: [
      {
        name: "boundaries",
        enforce: "pre",
        resolveId(id, importer) {
          if (formalSql && id === "./service" && importer?.endsWith("/src/config/axios/index.ts"))
            return aiBridge;
          if (id.endsWith("/AddSql.vue") && !formalSql)
            return dir + "/sql-stub.vue";
          if (
            formalSql &&
            [
              "AddSql.vue",
              "CodeMirror.vue",
              "DatasetEditorAssistant.vue",
              "AssistantChatFixture.vue",
              "AssistantConversationPanel.vue",
              "AssistantReference.vue",
              "AssistantProcess.vue",
              "AssistantSqlEvidence.vue",
              "AssistantAnswer.vue",
              "AssistantFailure.vue",
              "AssistantToolResult.vue",
            ].includes(path.basename(id))
          )
            return;
          if (
            id.endsWith(".vue") &&
            ![
              "index.vue",
              "DatasetUnion.vue",
              "CalcFieldEdit.vue",
              "CodeLayout.vue",
              "CodeMirror.vue",
              "DatasetNodeDetails.vue",
              "DatasetSemanticEditor.vue",
              "DatasetTableDetails.vue",
              "DatasetNodeMenu.vue",
              "DatasetPanelFullscreen.vue",
              "CreatDsGroup.vue",
              "HandleMore.vue",
              "UnionFieldList.vue",
            ].includes(path.basename(id))
          )
            return dir + "/stub.vue";
        },
        load(id) {
          if (id.endsWith(".svg"))
            return "export default {render(){return null}}";
        },
      },
      vue(),
      jsx(),
    ],
    resolve: {
      alias: [
        ...modules.map((find) => ({ find, replacement: bridge })),
        ...(formalSql
          ? [
              ...[
                "@/config/axios/error",
                "@/store/modules/user",
              ].map((find) => ({
                find: new RegExp("^" + find + "$"),
                replacement: aiBridge,
              })),
              ...[
                "@/components/icon-custom",
                "@/components/icon-group/field-list",
                "@/components/empty-background",
                "@/utils/ModelUtil",
                "@/api/variable",
              ].map((find) => ({ find, replacement: editorBridge })),
            ]
          : []),
        { find: "@", replacement: frontend + "/src" },
        ...[
          "vue",
          "element-plus-secondary",
          "lodash-es",
          "@vueuse/core",
          "dayjs",
          "snowflake-id",
          "@codemirror/lang-sql",
          "@codemirror/state",
          "@codemirror/view",
          "@codemirror/commands",
          "codemirror",
          "vue-types",
          ...(formalSql ? ["js-base64", "vue-clipboard3", "marked", "dompurify"] : []),
        ].map((find) => ({
          find,
          replacement: ["element-plus-secondary", "dayjs"].includes(find)
            ? frontend + "/node_modules/" + find
            : req.resolve(find),
        })),
      ],
      dedupe: ["vue"],
    },
    server: {
      host: "127.0.0.1",
      proxy: transportBackend ? {
        "/fixture-api/ai": {
          target: transportBackend, changeOrigin: true,
          headers: { "X-Test-Identity": "writer" },
          rewrite: path => path.replace("/fixture-api", "/de2api")
        },
        "/websocket": { target: transportBackend, ws: true, changeOrigin: true }
      } : undefined,
      port:
        process.env.DATASET_CALC_ASSISTANT_FIXTURE === "1"
          ? Number(process.env.DATASET_CALC_ASSISTANT_PORT || 14278)
          : formalSql
          ? Number(process.env.DATASET_SQL_ASSISTANT_PORT || 14277)
          : 4205,
      strictPort: true,
      fs: {
        allow: [
          dir,
          frontend,
          ...(formalSql
            ? [
                __dirname,
                path.dirname(aiBridge),
                require("node:fs").realpathSync(path.dirname(aiBridge)),
                fsRoot,
              ]
            : []),
        ],
      },
    },
  });
  await server.listen();
  url = "http://127.0.0.1:" + server.httpServer.address().port;
  console.log("Dataset editor fixture ready: " + url);
  process.on("SIGTERM", async () => {
    await server.close();
    await fs.rm(dir, { recursive: true, force: true });
    process.exit();
  });
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
