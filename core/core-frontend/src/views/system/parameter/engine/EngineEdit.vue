<script lang="ts" setup>
import icon_down_outlined1 from '@/assets/svg/icon_down_outlined-1.svg'
import icon_down_outlined from '@/assets/svg/icon_down_outlined.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import { ref, reactive, defineAsyncComponent, computed } from 'vue'
import { ElMessage, ElLoading } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import request from '@/config/axios'
import { Node } from '@/views/visualized/data/datasource/form/option'
import { cloneDeep } from 'lodash-es'
import { getDeEngine, getEngineSchema } from '@/api/datasource'
import { CustomPassword } from '@/components/custom-password'
import { Base64 } from 'js-base64'
import { parseConfigurationJson } from '@/utils/encryption'
import { Icon } from '@/components/icon-custom'
import { useAppStoreWithOut } from '@/store/modules/app'
const DatasourceEnableDataFilling = defineAsyncComponent(
  () => import('@/views/component/data-filling/DatasourceEnableDataFilling.vue')
)
const { t } = useI18n()
const appStore = useAppStoreWithOut()
const dialogVisible = ref(false)
const loadingInstance = ref(null)

const pluginDs = ref<Array<{ type: string; name: string }>>([])
const engineTypes = computed(() => {
  const types = [
    { type: 'pg', name: 'PostgreSQL' },
    { type: 'oracle', name: 'Oracle' },
    { type: 'mysql', name: 'MySQL' },
    { type: 'StarRocks', name: 'StarRocks' },
    { type: 'sqlServer', name: 'SQL Server' },
    { type: 'kingbase', name: 'Kingbase' },
    { type: 'gaussdb', name: 'GaussDB' },
    { type: 'h2', name: 'H2' }
  ]
  const dmPlugin = pluginDs.value.find(item => item.type === 'dm')
  if (dmPlugin) {
    types.push({ type: 'dm', name: dmPlugin.name || '达梦' })
  }
  return types
})
const engineTypeOptions = computed(() => {
  if (nodeInfo.type === 'h2') {
    return engineTypes.value
  }
  return engineTypes.value.filter(item => item.type !== 'h2')
})
const feLabelPrefix = computed(() => (nodeInfo.type === 'StarRocks' ? 'FE ' : ''))
const loadDsPlugin = () => {
  if (!appStore.getXpackValid) return
  request.get({ url: '/xpackComponent/dsPlugins' }).then(res => {
    pluginDs.value = res?.data || []
  })
}
loadDsPlugin()

const defaultRule = {
  name: [
    {
      required: true,
      message: t('datasource.input_name'),
      trigger: 'blur'
    },
    {
      min: 2,
      max: 64,
      message: t('datasource.input_limit_2_25', [2, 64]),
      trigger: 'blur'
    }
  ]
}
const configRules = {
  'configuration.dataBase': [
    {
      required: true,
      message: t('datasource.please_input_data_base'),
      trigger: 'blur'
    }
  ],
  'configuration.username': [
    {
      required: true,
      message: t('datasource.please_input_user_name'),
      trigger: 'blur'
    }
  ],
  'configuration.password': [
    {
      required: true,
      message: t('datasource.please_input_password'),
      trigger: 'blur'
    }
  ],
  'configuration.host': [
    {
      required: true,
      message: t('datasource._ip_address'),
      trigger: 'blur'
    }
  ],
  'configuration.jdbc': [
    {
      required: true,
      message: t('datasource.please_input_jdbc_url'),
      trigger: 'blur'
    }
  ],
  'configuration.extraParams': [
    {
      required: false,
      message: t('datasource.please_input_url'),
      trigger: 'blur'
    }
  ],
  'configuration.port': [
    {
      required: true,
      message: t('datasource.please_input_port'),
      trigger: 'blur'
    }
  ],
  'configuration.fePort': [
    {
      required: true,
      message: t('common.inputText') + 'FE ' + t('datasource.http_port'),
      trigger: 'blur'
    }
  ],
  'configuration.initialPoolSize': [
    {
      required: true,
      message: t('common.inputText') + ' ' + t('datasource.initial_pool_size'),
      trigger: 'blur'
    }
  ],
  'configuration.minPoolSize': [
    {
      required: true,
      message: t('common.inputText') + ' ' + t('datasource.min_pool_size'),
      trigger: 'blur'
    }
  ],
  'configuration.maxPoolSize': [
    {
      required: true,
      message: t('common.inputText') + ' ' + t('datasource.max_pool_size'),
      trigger: 'blur'
    }
  ],
  'configuration.queryTimeout': [
    {
      required: true,
      message: t('common.inputText') + ' ' + t('datasource.query_timeout'),
      trigger: 'blur'
    }
  ]
}
const rule = { ...cloneDeep(configRules), ...cloneDeep(defaultRule) }

const emits = defineEmits(['saved'])
const resetForm = () => {
  dialogVisible.value = false
  Object.assign(nodeInfo, cloneDeep(defaultInfo))
}

const reset = () => {
  resetForm()
}

const showLoading = () => {
  loadingInstance.value = ElLoading.service({ target: '.basic-param-drawer' })
}
const closeLoading = () => {
  loadingInstance.value?.close()
}
const showPriority = ref(false)
const defaultInfo = {
  name: '',
  createBy: '',
  creator: '',
  createTime: '',
  description: '',
  id: 0,
  size: 0,
  nodeType: '',
  type: '',
  fileName: '',
  configuration: {
    host: '',
    jdbc: '',
    port: 8081,
    fePort: 8030,
    beIp: '',
    bePort: 8040,
    dataBase: '',
    schema: '',
    connectionType: 'sid',
    username: '',
    password: '',
    extraParams: '',
    initialPoolSize: 50,
    minPoolSize: 50,
    maxPoolSize: 100,
    queryTimeout: 30
  },
  syncSetting: null,
  apiConfiguration: [],
  weight: 0
}
const nodeInfo = reactive(cloneDeep(defaultInfo))
const handleTypeChange = () => {
  nodeInfo.configuration = cloneDeep(defaultInfo.configuration)
  if (nodeInfo.type === 'StarRocks') {
    nodeInfo.configuration.port = 9030
    nodeInfo.configuration.fePort = 8030
    nodeInfo.configuration.beIp = ''
    nodeInfo.configuration.bePort = 8040
    nodeInfo.configuration.extraParams =
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  }
  schemas.value = []
  showSchema.value = false
  basicForm.value?.clearValidate()
}
const edit = () => {
  loadDsPlugin()
  getDeEngine()
    .then(async res => {
      let {
        name,
        createBy,
        id,
        createTime,
        creator,
        type,
        pid,
        configuration,
        syncSetting,
        fileName,
        size,
        description,
        lastSyncTime,
        enableDataFill
      } = res.data
      if (configuration) {
        configuration = await parseConfigurationJson(configuration)
      }
      Object.assign(nodeInfo, {
        name,
        pid,
        description,
        fileName,
        size,
        createTime,
        creator,
        createBy,
        id,
        type,
        configuration,
        syncSetting,
        lastSyncTime,
        enableDataFill
      })
      if (nodeInfo.type === 'oracle' && !nodeInfo.configuration?.connectionType) {
        nodeInfo.configuration.connectionType = 'sid'
      }
      dialogVisible.value = true
    })
    .catch(() => {
      // 权限不足或请求失败时保持抽屉关闭，错误提示由请求拦截器统一处理
      dialogVisible.value = false
    })
}
const basicForm = ref()

const showSchema = ref(false)
const schemas = ref([])
const getDsSchema = () => {
  showSchema.value = true
  const validateFrom = basicForm.value.validate
  let data = JSON.parse(JSON.stringify(nodeInfo)) as unknown as Omit<
    Node,
    'configuration' | 'apiConfiguration'
  > & {
    configuration: string
    apiConfiguration: string
  }
  validateFrom(val => {
    showSchema.value = false
    if (val) {
      data.configuration = Base64.encode(JSON.stringify(data.configuration))
      getEngineSchema(data).then(res => {
        schemas.value = (res.data || []).map(ele => ({
          value: ele,
          label: ele
        }))
        ElMessage.success(t('commons.success'))
      })
    }
  })
}

const validatorSchema = () => {
  basicForm.value.validateField('configuration.schema')
}

const submitForm = async () => {
  let data = JSON.parse(JSON.stringify(nodeInfo)) as unknown as Omit<
    Node,
    'configuration' | 'apiConfiguration'
  > & {
    configuration: string
    apiConfiguration: string
  }
  data.configuration = Base64.encode(JSON.stringify(data.configuration))
  basicForm.value.validate(result => {
    if (result) {
      showLoading()
      request
        .post({ url: '/engine/save', data: data })
        .then(res => {
          if (res !== undefined) {
            ElMessage.success(t('common.save_success'))
            emits('saved')
            reset()
          }
          closeLoading()
        })
        .catch(() => {
          closeLoading()
        })
    }
  })
}

const validate = async () => {
  let data = JSON.parse(JSON.stringify(nodeInfo)) as unknown as Omit<
    Node,
    'configuration' | 'apiConfiguration'
  > & {
    configuration: string
    apiConfiguration: string
  }
  data.configuration = Base64.encode(JSON.stringify(data.configuration))
  basicForm.value.validate(result => {
    if (result) {
      showLoading()
      request
        .post({ url: '/engine/validate', data: data })
        .then(res => {
          if (res !== undefined) {
            ElMessage.success(t('datasource.validate_success'))
          }
          closeLoading()
        })
        .catch(() => {
          closeLoading()
        })
    }
  })
}

defineExpose({
  edit
})
</script>

<template>
  <el-drawer
    :title="t('system.engine_settings')"
    v-model="dialogVisible"
    modal-class="basic-param-drawer"
    size="600px"
    direction="rtl"
  >
    <el-form
      ref="basicForm"
      require-asterisk-position="right"
      :model="nodeInfo"
      :rules="rule"
      label-width="80px"
      label-position="top"
    >
      <el-form-item :label="t('datasource.type')">
        <el-select v-model="nodeInfo.type" class="de-select" @change="handleTypeChange">
          <el-option
            v-for="item in engineTypeOptions"
            :key="item.type"
            :label="item.name"
            :value="item.type"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        :label="t('datasource.host')"
        prop="configuration.jdbc"
        v-if="nodeInfo.type === 'h2'"
      >
        <el-input
          v-model="nodeInfo.configuration.jdbc"
          :placeholder="t('data_source.jdbc_connection_string')"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item
        :label="feLabelPrefix + t('datasource.host')"
        prop="configuration.host"
        v-if="nodeInfo.type !== 'h2'"
      >
        <el-input
          v-model="nodeInfo.configuration.host"
          :placeholder="feLabelPrefix + t('datasource._ip_address')"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item
        :label="feLabelPrefix + t('datasource.port')"
        prop="configuration.port"
        v-if="nodeInfo.type !== 'h2'"
      >
        <el-input-number
          v-model="nodeInfo.configuration.port"
          autocomplete="off"
          step-strictly
          class="text-left"
          :min="0"
          :placeholder="t('common.inputText') + feLabelPrefix + t('datasource.port')"
          controls-position="right"
          type="number"
        />
      </el-form-item>
      <el-form-item
        :label="'FE ' + t('datasource.http_port')"
        prop="configuration.fePort"
        v-if="nodeInfo.type === 'StarRocks'"
      >
        <el-input-number
          v-model="nodeInfo.configuration.fePort"
          autocomplete="off"
          step-strictly
          class="text-left"
          :min="1"
          :max="65535"
          :placeholder="t('common.inputText') + 'FE ' + t('datasource.http_port') + '（8030）'"
          controls-position="right"
          type="number"
        />
      </el-form-item>
      <el-form-item :label="'BE ' + t('datasource.host')" v-if="nodeInfo.type === 'StarRocks'">
        <el-input
          v-model="nodeInfo.configuration.beIp"
          :placeholder="'BE ' + t('datasource.host') + ' ' + nodeInfo.configuration.host"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item :label="'BE ' + t('datasource.http_port')" v-if="nodeInfo.type === 'StarRocks'">
        <el-input-number
          v-model="nodeInfo.configuration.bePort"
          autocomplete="off"
          step-strictly
          class="text-left"
          :min="1"
          :max="65535"
          :placeholder="t('common.inputText') + 'BE ' + t('datasource.http_port') + '（8040）'"
          controls-position="right"
          type="number"
        />
      </el-form-item>
      <el-form-item
        :label="t('datasource.data_base')"
        prop="configuration.dataBase"
        v-if="nodeInfo.type !== 'dm'"
      >
        <el-input
          v-model="nodeInfo.configuration.dataBase"
          :placeholder="t('datasource.please_input_data_base')"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item
        v-if="nodeInfo.type === 'oracle'"
        :label="t('datasource.connection_mode')"
        prop="configuration.connectionType"
      >
        <el-radio v-model="nodeInfo.configuration.connectionType" label="sid">
          {{ t('datasource.oracle_sid') }}
        </el-radio>
        <el-radio v-model="nodeInfo.configuration.connectionType" label="serviceName">
          {{ t('datasource.oracle_service_name') }}
        </el-radio>
      </el-form-item>

      <el-form-item :label="t('datasource.user_name')">
        <el-input
          :placeholder="t('common.inputText') + t('datasource.user_name')"
          v-model="nodeInfo.configuration.username"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item :label="t('datasource.password')">
        <CustomPassword
          :reveal-resource-id="nodeInfo.id"
          reveal-secret-type="ENGINE_PASSWORD"
          :placeholder="t('common.inputText') + t('datasource.password')"
          show-password
          type="password"
          v-model="nodeInfo.configuration.password"
        />
      </el-form-item>
      <el-form-item
        v-if="
          ['oracle', 'sqlServer', 'pg', 'kingbase', 'gaussdb', 'redshift', 'db2', 'dm'].includes(
            nodeInfo.type
          )
        "
        class="schema-label"
        :prop="showSchema ? '' : 'configuration.schema'"
      >
        <template v-slot:label>
          <span class="name">{{ t('datasource.schema') }}<i class="required" /></span>
          <el-button text size="small" @click="getDsSchema()">
            <template #icon>
              <Icon name="icon_add_outlined">
                <icon_add_outlined class="svg-icon" />
              </Icon>
            </template>
            {{ t('datasource.get_schema') }}
          </el-button>
        </template>
        <el-select-v2
          v-model="nodeInfo.configuration.schema"
          :options="schemas"
          filterable
          :placeholder="t('common.please_select')"
          class="de-select"
          @change="validatorSchema"
          @blur="validatorSchema"
        />
      </el-form-item>
      <el-form-item :label="t('datasource.extra_params')">
        <el-input
          :placeholder="t('common.inputText') + t('datasource.extra_params')"
          v-model="nodeInfo.configuration.extraParams"
          autocomplete="off"
        />
      </el-form-item>
      <el-form-item>
        <span class="de-expand_engine" @click="showPriority = !showPriority"
          >{{ t('datasource.priority') }}
          <el-icon>
            <Icon
              ><component
                class="svg-icon"
                :is="showPriority ? icon_down_outlined : icon_down_outlined1"
              ></component
            ></Icon>
          </el-icon>
        </span>
      </el-form-item>

      <template v-if="showPriority">
        <el-row :gutter="24" class="mb16">
          <el-col :span="12">
            <el-form-item
              :label="t('datasource.initial_pool_size')"
              prop="configuration.initialPoolSize"
            >
              <el-input-number
                v-model="nodeInfo.configuration.initialPoolSize"
                controls-position="right"
                autocomplete="off"
                class="w100-input"
                :placeholder="t('common.inputText') + t('datasource.initial_pool_size')"
                type="number"
                :min="0"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('datasource.min_pool_size')" prop="configuration.minPoolSize">
              <el-input-number
                v-model="nodeInfo.configuration.minPoolSize"
                controls-position="right"
                autocomplete="off"
                class="w100-input"
                :placeholder="t('common.inputText') + t('datasource.min_pool_size')"
                type="number"
                :min="0"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="24">
          <el-col :span="12">
            <el-form-item :label="t('datasource.max_pool_size')" prop="configuration.maxPoolSize">
              <el-input-number
                v-model="nodeInfo.configuration.maxPoolSize"
                class="w100-input"
                controls-position="right"
                autocomplete="off"
                :placeholder="t('common.inputText') + t('datasource.max_pool_size')"
                type="number"
                :min="0"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item
              :label="`${t('datasource.query_timeout')}(${t('common.second')})`"
              prop="configuration.queryTimeout"
            >
              <el-input-number
                class="w100-input"
                v-model="nodeInfo.configuration.queryTimeout"
                controls-position="right"
                autocomplete="off"
                :placeholder="t('common.inputText') + t('datasource.query_timeout')"
                type="number"
                :min="0"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </template>
      <!--    数据填报      -->
      <DatasourceEnableDataFilling v-if="appStore.getXpackValid" :form="nodeInfo" />
    </el-form>
    <template #footer>
      <span class="dialog-footer">
        <el-button secondary @click="resetForm()">{{ t('common.cancel') }}</el-button>
        <el-button secondary @click="validate()">{{ t('datasource.validate') }}</el-button>
        <el-button type="primary" @click="submitForm()">
          {{ t('commons.save') }}
        </el-button>
      </span>
    </template>
  </el-drawer>
</template>
<style lang="less">
.basic-param-drawer {
  .de-expand_engine {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;
    line-height: 22px;
    color: var(--ed-color-primary);
    cursor: pointer;
    display: inline-flex;
    align-items: center;

    .ed-icon {
      margin-left: 4px;
    }
  }

  .w100-input {
    width: 100%;
  }
  .ed-drawer__footer {
    height: 64px !important;
    padding: 16px 24px !important;
    .dialog-footer {
      height: 32px;
      line-height: 32px;
    }
  }
  .ed-form-item__label {
    line-height: 22px !important;
    height: 22px !important;
  }
}
</style>
<style scoped lang="less">
.basic-param-drawer {
  .ed-form-item {
    margin-bottom: 16px;
  }
  .is-error {
    margin-bottom: 40px !important;
  }
  .edit-all-line {
    width: 552px !important;
  }
}
.setting-hidden-item {
  display: none !important;
}
.ds-task-form-inline {
  width: 100%;
  display: flex;
  .ed-input-number {
    width: 140px;
    margin: 0 6px;
  }
  .ed-select {
    width: 240px;
    :deep(.ed-input) {
      width: 100% !important;
    }
  }
  span.ds-span {
    margin-left: 6px;
  }
}
</style>
