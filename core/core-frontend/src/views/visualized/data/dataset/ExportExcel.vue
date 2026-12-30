<script lang="ts" setup>
import dvPreviewDownload from '@/assets/svg/icon_download_outlined.svg'
import deDelete from '@/assets/svg/de-delete.svg'
import icon_fileExcel_colorful from '@/assets/svg/icon_file-excel_colorful.svg'
import icon_refresh_outlined from '@/assets/svg/icon_refresh_outlined.svg'
import { ref, onMounted, onUnmounted, computed, reactive } from 'vue'
import { debounce } from 'lodash-es'
import { EmptyBackground } from '@/components/empty-background'
import { ElMessage, ElMessageBox, ElTabPane, ElTabs } from 'element-plus-secondary'
import {
  exportTasks,
  exportRetry,
  exportDelete,
  exportDeleteAll,
  exportDeletePost,
  exportTasksRecords,
  generateDownloadUri
} from '@/api/dataset'
import { useI18n } from '@/hooks/web/useI18n'
import { useEmitt } from '@/hooks/web/useEmitt'
import Icon from '@/components/icon-custom/src/Icon.vue'
import { useCache } from '@/hooks/web/useCache'
import { useAppStoreWithOut } from '@/store/modules/app'

const { t } = useI18n()
const state = reactive({
  paginationConfig: {
    currentPage: 1,
    pageSize: 10,
    total: 0
  }
})
const tableData = ref([])
const drawerLoading = ref(false)
const drawer = ref(false)
const msgDialogVisible = ref(false)
const msg = ref('')
const activeName = ref('ALL')
const multipleSelection = ref([])
const description = ref(t('data_set.no_tasks_yet'))
const tabList = ref([
  {
    label: t('data_set.exporting') + '(0)',
    name: 'IN_PROGRESS'
  },
  {
    label: t('data_set.success') + '(0)',
    name: 'SUCCESS'
  },
  {
    label: t('data_set.fail') + '(0)',
    name: 'FAILED'
  },
  {
    label: t('data_set.waiting') + '(0)',
    name: 'PENDING'
  },
  {
    label: t('data_set.all') + '(0)',
    name: 'ALL'
  }
])
let timer: ReturnType<typeof setTimeout>
let refreshId = 0
const handleClose = () => {
  drawer.value = false
  ++refreshId
  clearTimeout(timer)
}
const { wsCache } = useCache()
const desktop = wsCache.get('app.desktop')

const refreshOnExportFinished = debounce(() => {
  if (drawer.value) {
    getExportTasks()
  }
}, 300)

onUnmounted(() => {
  handleClose()
  refreshOnExportFinished.cancel()
})
const handleClick = (tab?: { paneName: string }) => {
  if (tab) {
    activeName.value = tab.paneName
    state.paginationConfig.currentPage = 1
    tableData.value = []
  }
  if (activeName.value === 'ALL') {
    description.value = t('data_export.no_file')
  } else if (activeName.value === 'FAILED') {
    description.value = t('data_export.no_failed_file')
  } else {
    description.value = t('data_export.no_task')
  }
  drawerLoading.value = true
  getExportTasks()
}

const getExportTasks = async (): Promise<void> => {
  clearTimeout(timer)
  const id = ++refreshId
  const { currentPage, pageSize } = state.paginationConfig
  const status = activeName.value
  try {
    const [counts, page] = await Promise.allSettled([
      exportTasksRecords(),
      exportTasks(currentPage, pageSize, status)
    ])
    if (id !== refreshId) return
    if (counts.status === 'fulfilled') {
      const labels: Record<string, string> = {
        ALL: t('data_set.all'),
        IN_PROGRESS: t('data_set.exporting'),
        SUCCESS: t('data_set.success'),
        FAILED: t('data_set.fail'),
        PENDING: t('data_set.waiting')
      }
      tabList.value.forEach(tab => {
        tab.label = labels[tab.name] + '(' + counts.value.data[tab.name] + ')'
      })
    }
    if (page.status !== 'fulfilled') return
    const { data } = page.value
    state.paginationConfig.total = data.total
    const lastPage = Math.max(1, Math.ceil(data.total / pageSize))
    if (currentPage > lastPage) {
      state.paginationConfig.currentPage = lastPage
      return getExportTasks()
    }
    // Keep the current selection while a running task reports more rows.
    const records = data.records
    if (
      records.length === tableData.value.length &&
      records.every((row, i) => row.id === tableData.value[i].id)
    ) {
      records.forEach((row, i) => Object.assign(tableData.value[i], row))
    } else {
      tableData.value = records
    }
  } finally {
    if (id === refreshId) {
      drawerLoading.value = false
      const running = tableData.value.some(row =>
        ['PENDING', 'IN_PROGRESS'].includes(row.exportStatus)
      )
      if (
        drawer.value &&
        !isDataEaseBi.value &&
        !appStore.getIsIframe &&
        (status === 'IN_PROGRESS' || (status === 'ALL' && running))
      ) {
        timer = setTimeout(getExportTasks, 3000)
      }
    }
  }
}

const streamProgress = (row: { msg?: string; exportProgress: string }) => {
  const count = /^rows:(\d+)$/.exec(row.msg || '')?.[1]
  if (!count) return ''
  return Number(row.exportProgress) === 98
    ? t('data_export.generating_file')
    : t('data_export.written_rows', { rows: Number(count).toLocaleString() })
}

useEmitt({
  name: 'task-export-topic-call',
  callback: refreshOnExportFinished
})

const init = params => {
  drawer.value = true
  if (params && params.activeName !== undefined) {
    activeName.value = params.activeName
  }
  handleClick()
}
const appStore = useAppStoreWithOut()
const isDataEaseBi = computed(() => appStore.getIsDataEaseBi)

onMounted(() => {
  if (isDataEaseBi.value || appStore.getIsIframe) {
    handleClick()
  }
})

const triggerDownload = uri => {
  const link = document.createElement('a')
  link.style.display = 'none'
  link.href = PATH_URL + uri
  link.download = ''
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
}

const downLoadAll = async () => {
  const tasks = multipleSelection.value.length === 0 ? tableData.value : multipleSelection.value
  for (const item of tasks) {
    try {
      const uri = await generateDownloadUri(item.id)
      triggerDownload(uri)
    } catch (error) {
      console.error(error)
    }
    await new Promise(resolve => setTimeout(resolve, 300))
  }
}
const showMsg = item => {
  msg.value = ''
  msg.value = item.msg
  msgDialogVisible.value = true
}
const timestampFormatDate = value => {
  if (!value) {
    return '-'
  }
  return new Date(value).toLocaleString()
}
import { PATH_URL } from '@/config/axios/service'
import GridTable from '../../../../components/grid-table/src/GridTable.vue'
const downloadClick = item => {
  generateDownloadUri(item.id).then(uri => {
    triggerDownload(uri)
  })
}

const retry = item => {
  exportRetry(item.id).then(() => {
    handleClick()
  })
}

const deleteField = item => {
  ElMessageBox.confirm(t('data_export.sure_del'), {
    confirmButtonType: 'danger',
    type: 'warning',
    autofocus: false,
    showClose: false
  })
    .then(() => {
      exportDelete(item.id).then(() => {
        ElMessage.success(t('commons.delete_success'))
        handleClick()
      })
    })
    .catch(() => {
      //   info(t('commons.delete_cancel'))
    })
}

const handleSelectionChange = val => {
  multipleSelection.value = val
}

const pageChange = index => {
  if (typeof index !== 'number') {
    return
  }
  state.paginationConfig.currentPage = index
  handleClick()
}
const sizeChange = size => {
  state.paginationConfig.currentPage = 1
  state.paginationConfig.pageSize = size
  handleClick()
}

const delAll = () => {
  if (multipleSelection.value.length === 0) {
    ElMessageBox.confirm(t('data_export.sure_del_all'), {
      confirmButtonType: 'danger',
      type: 'warning',
      autofocus: false,
      showClose: false
    })
      .then(() => {
        exportDeleteAll(
          activeName.value,
          multipleSelection.value.map(ele => ele.id)
        ).then(() => {
          ElMessage.success(t('commons.delete_success'))
          handleClick()
        })
      })
      .catch(() => {
        // info(t('commons.delete_cancel'))
      })
    return
  }

  ElMessageBox.confirm(t('data_export.sure_del'), {
    confirmButtonType: 'danger',
    type: 'warning',
    autofocus: false,
    showClose: false
  })
    .then(() => {
      exportDeletePost(multipleSelection.value.map(ele => ele.id)).then(() => {
        ElMessage.success(t('commons.delete_success'))
        handleClick()
      })
    })
    .catch(() => {
      //   info(t('commons.delete_cancel'))
    })
}

defineExpose({
  init,
  handleClose
})
</script>

<template>
  <div class="de-export-excel_content">
    <el-button
      v-if="isDataEaseBi || appStore.getIsIframe"
      class="de-refresh-Embedded"
      text
      @click="getExportTasks"
    >
      <template #icon>
        <Icon name="icon_refresh_outlined"><icon_refresh_outlined class="svg-icon" /></Icon>
      </template>
      {{ t('commons.refresh') }}
    </el-button>
    <el-tabs v-model="activeName" @tab-click="handleClick">
      <el-tab-pane v-for="tab in tabList" :key="tab.name" :label="tab.label" :name="tab.name" />
    </el-tabs>

    <el-button
      v-if="activeName === 'SUCCESS' && multipleSelection.length === 0"
      secondary
      @click="downLoadAll"
    >
      <template #icon>
        <Icon name="dv-preview-download"><dvPreviewDownload class="svg-icon" /></Icon>
      </template>
      {{ $t('data_export.download_all') }}
    </el-button>
    <el-button
      v-if="activeName === 'SUCCESS' && multipleSelection.length !== 0"
      secondary
      @click="downLoadAll"
    >
      <template #icon>
        <Icon name="dv-preview-download"><dvPreviewDownload class="svg-icon" /></Icon>
      </template>
      {{ $t('data_export.download') }}
    </el-button>
    <el-button v-if="multipleSelection.length === 0" secondary @click="delAll"
      ><template #icon>
        <Icon name="de-delete"><deDelete class="svg-icon" /></Icon> </template
      >{{ $t('data_export.del_all') }}
    </el-button>
    <el-button v-if="multipleSelection.length !== 0" secondary @click="delAll"
      ><template #icon>
        <Icon name="de-delete"><deDelete class="svg-icon" /></Icon> </template
      >{{ $t('commons.delete') }}
    </el-button>
    <div class="table-container" :class="!tableData.length && 'hidden-bottom'">
      <GridTable
        ref="multipleTable"
        :pagination="state.paginationConfig"
        :table-data="tableData"
        class="popper-max-width"
        @current-change="pageChange"
        @size-change="sizeChange"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="50" />
        <el-table-column prop="fileName" :label="$t('driver.file_name')" width="332">
          <template #default="scope">
            <div class="name-excel">
              <el-icon style="font-size: 24px">
                <Icon name="icon_file-excel_colorful"
                  ><icon_fileExcel_colorful class="svg-icon"
                /></Icon>
              </el-icon>
              <div class="name-content">
                <div class="fileName">{{ scope.row.fileName }}</div>
                <div
                  v-if="scope.row.exportStatus === 'FAILED'"
                  class="failed"
                  @click="showMsg(scope.row)"
                >
                  {{ $t('data_export.export_failed') }}
                </div>
                <div v-if="scope.row.exportStatus === 'SUCCESS'" class="success">
                  {{ scope.row.fileSize }}{{ scope.row.fileSizeUnit }}
                </div>
              </div>
            </div>
            <div v-if="scope.row.exportStatus === 'FAILED'" class="red-line" />
            <template v-if="scope.row.exportStatus === 'IN_PROGRESS'">
              <div v-if="streamProgress(scope.row)" class="stream-progress">
                {{ streamProgress(scope.row) }}
              </div>
              <el-progress v-else :percentage="+scope.row.exportProgress" />
            </template>
          </template>
        </el-table-column>
        <el-table-column prop="exportFromName" :label="$t('data_export.export_obj')" width="200" />
        <el-table-column prop="exportTime" width="180" :label="$t('data_export.export_time')">
          <template #default="scope">
            <span>{{ timestampFormatDate(scope.row.exportTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="exportFromType" width="120" :label="$t('data_export.export_from')">
          <template #default="scope">
            <span v-if="scope.row.exportFromType === 'dataset'">{{ t('data_set.data_set') }}</span>
            <span v-if="scope.row.exportFromType === 'spreadsheet'">{{
              t('spreadsheet.title')
            }}</span>
            <span v-if="scope.row.exportFromType === 'chart'">{{ t('data_set.view') }}</span>
            <span v-if="scope.row.exportFromType === 'data_filling'">{{
              t('data_fill.data_fill')
            }}</span>
            <span v-if="scope.row.exportFromType === 'log'">{{ t('operate_log.name') }}</span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="!desktop"
          prop="orgName"
          :label="t('data_set.organization')"
          width="200"
        />
        <el-table-column fixed="right" prop="operate" width="90" :label="$t('commons.operating')">
          <template #default="scope">
            <el-tooltip
              v-if="scope.row.exportStatus === 'SUCCESS'"
              effect="dark"
              :content="t('data_set.download')"
              placement="top"
            >
              <el-button text @click="downloadClick(scope.row)">
                <template #icon>
                  <el-icon>
                    <Icon name="dv-preview-download"><dvPreviewDownload class="svg-icon" /></Icon>
                  </el-icon>
                </template>
              </el-button>
            </el-tooltip>

            <el-tooltip
              v-if="scope.row.exportStatus === 'FAILED'"
              effect="dark"
              :content="t('data_set.re_export')"
              placement="top"
            >
              <el-button text @click="retry(scope.row)">
                <template #icon>
                  <Icon name="icon_refresh_outlined"
                    ><icon_refresh_outlined class="svg-icon"
                  /></Icon>
                </template>
              </el-button>
            </el-tooltip>

            <el-tooltip effect="dark" :content="t('data_set.delete')" placement="top">
              <el-button text @click="deleteField(scope.row)">
                <template #icon>
                  <Icon name="de-delete"><deDelete class="svg-icon" /></Icon>
                </template>
              </el-button>
            </el-tooltip>
          </template>
        </el-table-column>
        <template #empty>
          <empty-background :description="description" img-type="noneWhite" />
        </template>
      </GridTable>
    </div>
  </div>

  <el-dialog :title="t('data_set.reason_for_failure')" v-model="msgDialogVisible" width="30%">
    <span>{{ msg }}</span>
    <template v-slot:footer>
      <span class="dialog-footer">
        <el-button type="primary" @click="msgDialogVisible = false">{{
          t('data_set.closure')
        }}</el-button>
      </span>
    </template>
  </el-dialog>
</template>

<style lang="less">
.de-export-excel_content {
  height: 100%;
  width: 100%;
  position: relative;

  .de-refresh-Embedded {
    position: absolute;
    right: 16px;
    top: 12px;
    z-index: 1;
  }

  .ed-tabs {
    .ed-tabs__header {
      margin-bottom: 24px;
    }
  }

  .table-container {
    margin-top: 16px;
    height: calc(100vh - 190px);

    .ed-table .cell {
      padding-left: 12px;
      padding-right: 12px;
    }

    &.hidden-bottom {
      .ed-table::before {
        display: none;
      }
    }

    .name-excel {
      display: flex;
      align-items: center;
      .name-content {
        max-width: 280px;
        margin-left: 4px;
        .fileName {
          overflow: hidden;
          white-space: nowrap;
          text-overflow: ellipsis;
          width: 100%;
          font-size: 14px;
          font-weight: 400;
          line-height: 22px;
        }

        .failed {
          font-size: 12px;
          font-weight: 400;
          line-height: 20px;
          color: #f54a45;
          cursor: pointer;
        }

        .success {
          font-size: 12px;
          font-weight: 400;
          line-height: 20px;
          color: #8f959e;
        }
      }
    }

    th.ed-table__cell.is-leaf {
      border-color: #e5e6eb;
    }

    .stream-progress {
      padding-left: 28px;
      font-size: 12px;
      line-height: 20px;
      color: #646a73;
    }

    .red-line {
      width: 100%;
      height: 4px;
      background: #f54a45;
      position: absolute;
      left: 0;
      bottom: 0;
    }
  }
}
</style>
