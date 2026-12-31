<template>
  <div class="member-dialog-wrap">
    <el-dialog
      v-model="dialogVisible"
      width="840"
      destroy-on-close
      class="member-dialog"
      align-center
      :close-on-click-modal="false"
    >
      <div class="member-dialog-container">
        <div class="member-dialog-header">
          <span>{{ t('org.add_member') }}</span>
          <el-icon class="dialog-close" @click="dialogVisible = false">
            <Close />
          </el-icon>
        </div>
        <div class="member-dialog-main">
          <!-- Left: candidate users -->
          <div class="dialog-left">
            <div class="search-head">
              <el-input
                v-model="candidateKeyword"
                clearable
                :placeholder="t('commons.search')"
                :prefix-icon="Search"
                @input="loadCandidates"
              />
            </div>
            <div class="candidate-toolbar">
              <el-checkbox
                :model-value="selectAll"
                :indeterminate="selectAllIndeterminate"
                @change="handleSelectAll"
              >
                {{ t('dataset.check_all') }}
              </el-checkbox>
            </div>
            <div v-if="candidateLoading" class="candidate-skeleton">
              <el-skeleton animated>
                <template #template>
                  <div v-for="i in 8" :key="i" class="candidate-skeleton-item">
                    <el-skeleton-item variant="circle" class="skeleton-avatar" />
                    <el-skeleton-item variant="text" class="skeleton-text" />
                  </div>
                </template>
              </el-skeleton>
            </div>
            <div v-else class="candidate-list">
              <el-tooltip
                v-for="user in filteredCandidates"
                :key="user.id"
                :content="getDisplayName(user)"
                placement="top"
                effect="dark"
                popper-class="member-tooltip"
                :disabled="!overflowMap[`c-${user.id}`]"
              >
                <div class="candidate-item">
                  <el-checkbox :model-value="isSelected(user.id)" @change="toggleSelect(user)">
                    <span :ref="el => setSpanRef(`c-${user.id}`, el)" class="user-item-span">
                      <span class="user-item-icon">
                        <el-icon><User /></el-icon>
                      </span>
                      <span class="user-name">{{ user.name }}</span>
                      <span class="user-account">({{ user.account }})</span>
                    </span>
                  </el-checkbox>
                </div>
              </el-tooltip>
              <div v-if="!filteredCandidates.length" class="empty-tip">
                {{ t('commons.no_result') }}
              </div>
            </div>
          </div>

          <!-- Right: selected users -->
          <div class="dialog-right">
            <div class="selected-header">
              <span>{{ t('org.selected_count', [selectedUsers.length]) }}</span>
              <el-select
                v-model="selectedRoleIds"
                multiple
                filterable
                collapse-tags
                popper-class="role-mark_dialog"
                :placeholder="t('org.select_member_role')"
                style="flex: 1; min-width: 120px"
              >
                <el-option-group v-for="group in roleList" :key="group.label" :label="group.label">
                  <el-option
                    v-for="role in group.options"
                    :key="role.id"
                    :value="role.id"
                    :label="role.name"
                  >
                    <span>{{ role.name }}</span>
                    <span v-if="role.root" class="role-mark">{{ $t('role.system') }}</span>
                    <span v-else-if="role.readonly" class="role-mark-de">{{
                      $t('role.staff')
                    }}</span>
                    <span v-else class="role-mark-de">{{ $t('role.manager') }}</span>
                  </el-option>
                </el-option-group>
              </el-select>
              <span class="clear-btn" @click="clearSelected">
                {{ t('sync_task.clear_button') }}
              </span>
            </div>
            <div class="selected-list">
              <el-tooltip
                v-for="user in selectedUsers"
                :key="user.id"
                :content="getDisplayName(user)"
                placement="top"
                effect="dark"
                popper-class="member-tooltip"
                :disabled="!overflowMap[`s-${user.id}`]"
              >
                <div class="selected-item">
                  <span :ref="el => setSpanRef(`s-${user.id}`, el)" class="user-item-span">
                    <span class="user-item-icon">
                      <el-icon><User /></el-icon>
                    </span>
                    <span class="user-name">{{ user.name }}</span>
                    <span class="user-account">({{ user.account }})</span>
                  </span>
                  <el-icon class="remove-hover-icon" @click="removeSelected(user)">
                    <Close />
                  </el-icon>
                </div>
              </el-tooltip>
              <el-empty
                v-if="!selectedUsers.length"
                :image="emptyStateIcons['no-data']"
                :description="t('org.no_selected_member')"
                :image-size="60"
              />
            </div>
          </div>
        </div>
        <div class="member-dialog-footer">
          <el-button @click="dialogVisible = false">{{ t('commons.cancel') }}</el-button>
          <el-button
            :type="selectedUsers.length ? 'primary' : 'info'"
            :disabled="!selectedUsers.length"
            @click="confirmAdd"
          >
            {{ t('commons.add') }}
          </el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script lang="ts" setup>
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { User, Close, Search } from '@element-plus/icons-vue'
import { sysOrgMemberCandidatesApi, sysOrgMemberAddApi } from './api'
import { roleOptionForUserApi } from '@/api/user'
import { ElMessage } from 'element-plus-secondary'

const { t } = useI18n()

const emit = defineEmits(['saved'])
const dialogVisible = ref(false)

const orgId = ref<string>()
const candidateKeyword = ref('')
const allCandidates = ref<any[]>([])
const candidateLoading = ref(false)
const selectedUserIds = ref<Set<number>>(new Set())
const selectedRoleIds = ref<number[]>([])
const roleList = ref([
  { label: t('role.system_role'), options: [] },
  { label: t('role.custom_role'), options: [] }
])
const filteredCandidates = computed(() => {
  if (!candidateKeyword.value) return allCandidates.value
  const kw = candidateKeyword.value.toLowerCase()
  return allCandidates.value.filter(
    u => u.name.toLowerCase().includes(kw) || u.account.toLowerCase().includes(kw)
  )
})

const selectedUsers = ref<any[]>([])

const spanRefs = new Map<string, HTMLElement>()
const overflowMap = ref<Record<string, boolean>>({})

const getDisplayName = (user: any) => `${user.name} (${user.account})`

const setSpanRef = (key: string, el: any) => {
  if (el) {
    spanRefs.set(key, el)
  } else {
    spanRefs.delete(key)
  }
}

const measureOverflow = () => {
  const next: Record<string, boolean> = {}
  spanRefs.forEach((el, key) => {
    next[key] = Array.from(el.querySelectorAll<HTMLElement>('.user-name, .user-account')).some(
      child => child.scrollWidth > child.clientWidth + 1
    )
  })
  overflowMap.value = next
}

watch(
  [filteredCandidates, selectedUsers],
  async () => {
    await nextTick()
    measureOverflow()
  },
  { deep: true, flush: 'post' }
)

onMounted(() => window.addEventListener('resize', measureOverflow))
onBeforeUnmount(() => window.removeEventListener('resize', measureOverflow))

const selectAll = computed(
  () =>
    filteredCandidates.value.length > 0 &&
    filteredCandidates.value.every(u => selectedUserIds.value.has(u.id))
)

const selectAllIndeterminate = computed(() => {
  const selectedCount = filteredCandidates.value.filter(u => selectedUserIds.value.has(u.id)).length
  return selectedCount > 0 && selectedCount < filteredCandidates.value.length
})

const open = async (oid: string) => {
  orgId.value = oid
  selectedUserIds.value = new Set()
  selectedUsers.value = []
  selectedRoleIds.value = []
  candidateKeyword.value = ''
  dialogVisible.value = true
  await loadCandidates()
  await loadRoleOptions()
}

const loadCandidates = async () => {
  candidateLoading.value = true
  try {
    const res = await sysOrgMemberCandidatesApi({
      keyword: candidateKeyword.value
    })
    allCandidates.value = res.data || []
  } finally {
    candidateLoading.value = false
  }
}

const loadRoleOptions = async () => {
  const res = await roleOptionForUserApi({ oid: orgId.value })
  const roles = res.data || []
  roleList.value[0].options = roles.filter(r => r.root)
  roleList.value[1].options = roles.filter(r => !r.root)
}

const isSelected = (id: number) => selectedUserIds.value.has(id)

const toggleSelect = (user: any) => {
  if (selectedUserIds.value.has(user.id)) {
    selectedUserIds.value.delete(user.id)
    selectedUsers.value = selectedUsers.value.filter(item => item.id !== user.id)
  } else {
    selectedUserIds.value.add(user.id)
    if (!selectedUsers.value.some(item => item.id === user.id)) {
      selectedUsers.value.push(user)
    }
  }
}

const handleSelectAll = (val: boolean) => {
  if (val) {
    filteredCandidates.value.forEach(u => {
      selectedUserIds.value.add(u.id)
      if (!selectedUsers.value.some(item => item.id === u.id)) {
        selectedUsers.value.push(u)
      }
    })
    return
  }
  const visibleIds = new Set(filteredCandidates.value.map(u => u.id))
  visibleIds.forEach(id => selectedUserIds.value.delete(id))
  selectedUsers.value = selectedUsers.value.filter(item => !visibleIds.has(item.id))
}

const removeSelected = (user: any) => {
  selectedUserIds.value.delete(user.id)
  selectedUsers.value = selectedUsers.value.filter(item => item.id !== user.id)
}

const clearSelected = () => {
  selectedUserIds.value.clear()
  selectedUsers.value = []
}

const confirmAdd = async () => {
  /* if (!selectedRoleIds.value?.length) {
    ElMessage.warning(t('org.select_member_role'))
    return
  } */
  await sysOrgMemberAddApi({
    orgId: orgId.value,
    userIds: Array.from(selectedUserIds.value),
    roleIds: selectedRoleIds.value
  })
  ElMessage.success(t('sync_task.add_success'))
  dialogVisible.value = false
  emit('saved')
}

defineExpose({ open })
</script>

<style lang="less" scoped>
.member-dialog-wrap {
  :deep(.member-dialog) {
    height: 580px !important;
    .ed-dialog__header {
      display: none !important;
    }
    .ed-dialog__body {
      height: 100% !important;
    }
  }
}
.member-dialog-container {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.member-dialog-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: 24px;
  span {
    height: 24px;
    line-height: 24px;
    font-size: 16px;
    font-weight: 500;
    color: #1f2329;
  }
  .dialog-close {
    width: 28px;
    height: 28px;
    padding: 4px;
    font-size: 20px;
    color: #646a73;
    border-radius: 4px;
    cursor: pointer;
    &:hover {
      background: #1f23291a;
    }
    &:active {
      background: #1f232933;
    }
  }
}
.member-dialog-main {
  display: flex;
  height: 428px;
  margin: 24px 0;
  border: 1px solid #dee0e3;
  border-radius: 6px;
  overflow: hidden;
}
.dialog-left,
.dialog-right {
  display: flex;
  flex-direction: column;
  width: 50%;
  height: 100%;
}
.dialog-left {
  border-right: 1px solid #dee0e3;
}
.search-head {
  height: 56px;
  padding: 16px 16px 8px;
  box-sizing: border-box;
}
.candidate-toolbar {
  display: flex;
  align-items: center;
  height: 38px;
  padding-left: 16px;
  cursor: pointer;
  :deep(.ed-checkbox),
  :deep(.ed-checkbox__label),
  :deep(.ed-checkbox__original) {
    cursor: pointer;
  }
}
.candidate-list,
.selected-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.candidate-item {
  display: flex;
  align-items: center;
  height: 44px;
  margin: 0 8px;
  padding-left: 8px;
  border-radius: 6px;
  cursor: pointer;
  :deep(.ed-checkbox) {
    flex: 1;
    min-width: 0;
    height: 100%;
    margin-right: 0;
  }
  :deep(.ed-checkbox__label) {
    display: flex;
    align-items: center;
    flex: 1;
    min-width: 0;
    cursor: pointer;
  }
  :deep(.ed-checkbox__original) {
    cursor: pointer;
  }
  &:hover {
    background-color: #1f23291a;
  }
}
.candidate-skeleton {
  flex: 1;
  padding: 0 16px;
  overflow: hidden;
  .candidate-skeleton-item {
    display: flex;
    align-items: center;
    height: 44px;
  }
  .skeleton-avatar {
    width: 28px;
    height: 28px;
    margin-right: 8px;
    flex-shrink: 0;
  }
  .skeleton-text {
    width: 55%;
    height: 14px;
  }
}
.empty-tip {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  font-size: 14px;
  color: #8f959e;
}
.selected-header {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 56px;
  padding: 0 16px;
  box-sizing: border-box;
  font-size: 14px;
  color: #1f2329;
  > span:first-child {
    white-space: nowrap;
    flex-shrink: 0;
  }
  .clear-btn {
    height: 26px;
    line-height: 26px;
    padding: 0 4px;
    border-radius: 6px;
    color: var(--ed-color-primary, #3370ff);
    cursor: pointer;
    white-space: nowrap;
    flex-shrink: 0;
    &:hover {
      background-color: var(--ed-color-primary-1a, #3370ff1a);
    }
  }
}
.selected-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 44px;
  margin: 0 8px;
  padding: 0 4px 0 8px;
  border-radius: 6px;
  cursor: pointer;
  &:hover {
    background-color: #1f23291a;
  }
  .remove-hover-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 24px;
    height: 24px;
    margin-left: 8px;
    flex-shrink: 0;
    padding: 4px;
    border-radius: 4px;
    cursor: pointer;
    font-size: 16px;
    color: #646a73;
    &:hover {
      background-color: #1f23291a;
    }
    &:active {
      background-color: #1f232933;
    }
  }
}
.user-item-span {
  display: flex;
  align-items: center;
  flex: 1;
  height: 22px;
  min-width: 0;
  font-size: 14px;
  line-height: 22px;
  .user-item-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    margin-right: 8px;
    flex-shrink: 0;
    border-radius: 50%;
    background-color: var(--ed-color-primary, #3370ff);
    color: #ffffff;
    font-size: 16px;
  }
  .user-name {
    color: #1f2329;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .user-account {
    margin-left: 4px;
    color: #8d9199;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.member-dialog-footer {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  height: 32px;
}
</style>
<style lang="less">
.member-tooltip.ed-popper.is-dark {
  --ed-popper-bg-color-dark: #1f2329;
  padding: 8px 12px;
  font-size: 14px;
  line-height: 22px;
  color: #ffffff;
  background-color: #1f2329;
  border: none;
  border-radius: 4px;
  box-shadow: 0 4px 8px #1f23291a;

  > .ed-popper__arrow {
    width: 8px !important;
    height: 8px !important;
    &::before {
      width: 8px;
      height: 8px;
      background-color: #1f2329;
      border-color: #1f2329;
    }
  }

  &[data-popper-placement^='top'] > .ed-popper__arrow {
    bottom: -4px !important;
  }
}

.role-mark_dialog {
  .role-mark,
  .role-mark-de {
    margin-left: 8px;
    border-radius: 2px;
    padding: 0 6px;
    font-size: 12px;
  }

  .role-mark {
    color: var(--ed-color-primary);
    background: var(--ed-color-primary-33);
    line-height: 20px;
  }

  .role-mark-de {
    background: #1f23291a;
    color: #646a73;
  }
}
</style>
