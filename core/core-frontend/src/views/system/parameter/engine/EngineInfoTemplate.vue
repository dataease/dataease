<template>
  <InfoTemplate
    ref="infoTemplate"
    setting-key="basic"
    :show-validate="canManage"
    :show-edit="canManage"
    style="padding-bottom: 0"
    :setting-title="t('system.engine_settings')"
    :setting-data="templateList"
    @edit="edit"
    @check="validateById"
  />
  <div class="de-expand_content" :style="{ marginBottom: showPriority ? '4px' : '24px' }">
    <div class="de-expand-engine" @click="showPriority = !showPriority">
      {{ t('datasource.priority') }}
      <el-icon>
        <Icon
          ><component
            class="svg-icon"
            :is="showPriority ? icon_down_outlined : icon_down_outlined1"
          ></component
        ></Icon>
      </el-icon>
    </div>
  </div>
  <InfoTemplate
    v-if="showPriority"
    ref="infoTemplateTime"
    style="padding-top: 0"
    hide-head
    :setting-data="templateListTime"
  />
  <!--    数据填报      -->
  <DatasourceDataFillingInfo
    v-if="appStore.getXpackValid"
    style="max-width: 100%; padding: 0 24px 8px"
    :nodeInfo="xPackInfo"
  >
  </DatasourceDataFillingInfo>
</template>

<script lang="ts" setup>
import icon_down_outlined1 from '@/assets/svg/icon_down_outlined-1.svg'
import icon_down_outlined from '@/assets/svg/icon_down_outlined.svg'
import { ref, nextTick, defineAsyncComponent } from 'vue'
import { SettingRecord } from '@/views/system/common/SettingTemplate'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import InfoTemplate from '@/views/system/common/InfoTemplate.vue'
import { dsTypes } from '@/views/visualized/data/datasource/form/option'
import { getDeEngine } from '@/api/datasource'
import { subjectPermissionApi } from '@/api/auth'
import request from '@/config/axios'
import { parseConfigurationJson } from '@/utils/encryption'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useUserStoreWithOut } from '@/store/modules/user'
const DatasourceDataFillingInfo = defineAsyncComponent(
  () => import('@/views/component/data-filling/DatasourceDataFillingInfo.vue')
)
const { t } = useI18n()
const appStore = useAppStoreWithOut()
const userStore = useUserStoreWithOut()
const canManage = ref(!appStore.getXpackValid)
const typeMap = dsTypes.reduce((pre, next) => {
  pre[next.type] = next.name
  return pre
}, {})
typeMap['h2'] = 'H2'
const loadDsPlugin = () => {
  if (!appStore.getXpackValid) return Promise.resolve()
  return request.get({ url: '/xpackComponent/dsPlugins' }).then(res => {
    ;(res?.data || []).forEach(item => {
      typeMap[item.type] = item.name
    })
  })
}
const showPriority = ref(true)
let nodeInfoId
const infoTemplate = ref()
const infoTemplateTime = ref()
const templateList = ref<SettingRecord[]>([])
const templateListTime = ref<SettingRecord[]>([])
const xPackInfo = ref({ enableDataFill: false, type: undefined })
const loadManagePermission = async () => {
  if (!appStore.getXpackValid || userStore.uid === '1') {
    canManage.value = true
    return
  }
  try {
    const res = await subjectPermissionApi({
      id: userStore.uid,
      type: 0,
      flag: 'menu',
      system: true
    })
    const permissions = res?.data?.permissions || []
    canManage.value = permissions.some(
      item => String(item.id) === '16' && Number(item.weight) === 9
    )
  } catch (e) {
    canManage.value = false
  }
}
const getEngine = () => {
  loadManagePermission()
  getDeEngine().then(async res => {
    let { id, type, configuration } = res.data
    xPackInfo.value.enableDataFill = !!res.data.enableDataFill
    xPackInfo.value.type = type
    if (configuration) {
      configuration = await parseConfigurationJson(configuration)
    }
    nodeInfoId = id
    templateListTime.value = [
      {
        pkey: 'datasource.initial_pool_size',
        pval: configuration?.initialPoolSize || 5,
        type: '',
        sort: 0
      },
      {
        pkey: 'datasource.min_pool_size',
        pval: configuration?.minPoolSize || 5,
        type: '',
        sort: 0
      },
      {
        pkey: 'datasource.max_pool_size',
        pval: configuration?.maxPoolSize || 5,
        type: '',
        sort: 0
      },
      {
        pkey: 'datasource.query_timeout',
        pval: `${configuration?.queryTimeout || 30}${t('common.second')}`,
        type: '',
        sort: 0
      }
    ]

    templateList.value = [
      {
        pkey: t('system.engine_type'),
        pval: typeMap[type],
        type: '',
        sort: 0
      },
      ...(type === 'h2'
        ? [
            {
              pkey: t('data_source.jdbc_connection_string'),
              pval: configuration?.jdbc || configuration?.jdbcUrl,
              type: '',
              sort: 0
            }
          ]
        : [
            {
              pkey: type === 'StarRocks' ? 'FE ' + t('datasource.host') : 'datasource.host',
              pval: configuration?.host,
              type: '',
              sort: 0
            },
            {
              pkey: 'datasource.port',
              pval: configuration?.port,
              type: '',
              sort: 0
            }
          ]),
      ...(type === 'StarRocks'
        ? [
            {
              pkey: 'datasource.http_port',
              pval: configuration?.fePort,
              type: '',
              sort: 0
            },
            {
              pkey: 'BE ' + t('datasource.host'),
              pval: configuration?.beIp,
              type: '',
              sort: 0
            },
            {
              pkey: 'datasource.http_port',
              pval: configuration?.bePort,
              type: '',
              sort: 0
            }
          ]
        : []),
      {
        pkey: 'datasource.data_base',
        pval: configuration?.dataBase,
        type: '',
        sort: 0
      },
      ...(type === 'gbase8c'
        ? [{ pkey: 'datasource.schema', pval: configuration?.schema, type: '', sort: 0 }]
        : []),
      {
        pkey: 'datasource.user_name',
        pval: configuration?.username,
        type: '',
        sort: 0
      },
      {
        pkey: 'datasource.extra_params',
        pval: configuration?.extraParams,
        type: '',
        sort: 0
      }
    ]
    nextTick(() => {
      infoTemplate.value.init()
      infoTemplateTime.value.init()
    })
  })
}
loadDsPlugin().finally(getEngine)

defineExpose({
  getEngine
})
const emits = defineEmits(['edit'])
const edit = () => {
  emits('edit')
}

const validateById = async () => {
  request.post({ url: '/engine/validate/' + nodeInfoId }).then(res => {
    if (res !== undefined) {
      ElMessage.success(t('datasource.validate_success'))
    }
  })
}
</script>
<style lang="less" scoped>
.de-expand_content {
  height: 22px;
  display: inline-flex;
  align-items: center;
  .de-expand-engine {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;
    line-height: 22px;
    color: var(--ed-color-primary);
    cursor: pointer;
    margin-left: 24px;
    height: 22px;
    display: inline-flex;
    align-items: center;

    .ed-icon {
      margin-left: 4px;
    }
  }
}
</style>
