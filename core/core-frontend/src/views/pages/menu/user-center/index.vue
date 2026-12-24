<script lang="ts" setup>
import { ref, reactive, watch, computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import UserForm from '@/views/menu/user-center/UserForm.vue'
import UpdatePwd from '@/views/menu/user-center/UpdatePwd.vue'
import ApiKey from '@/views/menu/user-center/ApiKey.vue'
import router from '@/router'
import { personInfoApi, roleOptionForUserApi } from '@/api/user'
import { useUserStoreWithOut } from '@/store/modules/user'
import AccountBinding from '@/views/menu/user-center/AccountBinding.vue'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useCache } from '@/hooks/web/useCache'
import request from '@/config/axios'
const userStore = useUserStoreWithOut()
const appStore = useAppStoreWithOut()

const isAdmin = computed(() => userStore.getUid === '1')
const { t } = useI18n()

const { wsCache } = useCache()
const inPlatformClient = computed(() => !!wsCache.get('de-platform-client'))
const globalMfaStatus = ref(0)
const userMfaBound = ref(false)
const tabs = [
  {
    label: t('commons.personal_info'),
    value: 'info'
  },
  {
    label: t('user.change_password'),
    value: 'updatePwd'
  },
  {
    label: 'API Key',
    value: 'apiKey'
  }
]
if (inPlatformClient.value) {
  tabs.splice(1, 1)
}

const activeTab = ref('info')
const handleTabClick = tab => {
  activeTab.value = tab
  switch (tab) {
    case 'info':
      break
    case 'updatePwd':
      break
    case 'apiKey':
      break
    default:
      break
  }
}

const userForm = ref()

const edit = () => {
  userForm.value.edit()
}

const staticForm = ref({
  id: null,
  account: null,
  name: null,
  phone: null,
  email: null,
  roleIds: [],
  enable: false,
  roleNames: [],
  mfaEnable: false,
  origin: 0
})

const roleList = ref([])
const queryForm = () => {
  personInfoApi().then(res => {
    const data = res.data
    const map = {}
    if (roleList.value?.length) {
      roleList.value.forEach(role => {
        map[role['id']] = role
      })
    }
    const roleNames = data.roleIds?.length
      ? data.roleIds.map(roleId => map[roleId]?.name).filter(item => !!item)
      : []
    staticForm.value = reactive({ ...res.data, ...{ roleNames: roleNames } })
  })
}
const queryRole = (resolve, reject) => {
  const param = {}
  if (isAdmin.value) {
    resolve(null)
  }
  roleOptionForUserApi(param)
    .then(res => {
      const roles = res.data
      roleList.value = roles
      resolve && resolve(res)
    })
    .catch(e => {
      reject && reject(e)
    })
}
const p = new Promise((resolve, reject) => {
  queryRole(resolve, reject)
})
p.then(() => {
  queryForm()
})

const saved = () => {
  queryForm()
}

const switchTab = (index: number) => {
  if (index) {
    const tabNames = ['info', 'updatePwd', 'apiKey']
    if (inPlatformClient.value && index !== 1) {
      activeTab.value = 'apiKey'
    } else {
      activeTab.value = tabNames[index - 1]
    }
  }
}

const queryGlobalMfaStatus = () => {
  const url = '/perSetting/mfaStatus'
  request.get({ url }).then(res => {
    globalMfaStatus.value = res.data
  })
}
const queryMfaBound = () => {
  const url = '/user/mfabound'
  request.get({ url }).then(res => {
    userMfaBound.value = !!res.data
  })
}
const refreshMfa = (val: boolean) => {
  userMfaBound.value = val
}
queryGlobalMfaStatus()
queryMfaBound()

watch(
  () => router.currentRoute.value.query.tab,
  () => {
    const tab = router.currentRoute.value.query.tab
    if (tab) {
      const index = parseInt(tab + '')
      switchTab(index)
    }
  },
  {
    immediate: true
  }
)
</script>

<template>
  <div class="user-center flex-align-center">
    <div class="user-center-container">
      <div class="user-tabs">
        <div class="tabs-title flex-align-center">
          {{ t('commons.user_center') }}
        </div>
        <el-divider />
        <div
          @click="handleTabClick(tab.value)"
          :key="tab.value"
          v-for="tab in tabs"
          style="font-size: 14px"
          class="list-item_primary"
          :class="[activeTab === tab.value && 'active']"
        >
          {{ tab.label }}
        </div>
      </div>
      <div class="user-info">
        <template v-if="activeTab === 'info'">
          <div class="base-info">
            <div class="info-title flex-align-center">
              <span class="title">
                {{ t('datasource.basic_info') }}
              </span>
              <el-button @click="edit" type="primary">{{ t('common.edit') }} </el-button>
            </div>
            <el-row>
              <el-col :span="12">
                <div class="base-info-item mt12">
                  <p class="label">{{ t('user.name') }}</p>
                  <p class="value">{{ staticForm.name }}</p>
                </div>
              </el-col>
              <el-col :span="12">
                <div class="base-info-item">
                  <p class="label">{{ t('user.account') }}</p>
                  <p class="value">{{ staticForm.account }}</p>
                </div>
              </el-col>
            </el-row>
            <el-row>
              <el-col :span="12">
                <div class="base-info-item">
                  <p class="label">{{ t('commons.email') }}</p>
                  <p class="value">{{ staticForm.email }}</p>
                </div>
              </el-col>
              <el-col :span="12">
                <div class="base-info-item">
                  <p class="label">{{ t('commons.phone') }}</p>
                  <p class="value">{{ staticForm.phone || '-' }}</p>
                </div>
              </el-col>
            </el-row>
            <el-row>
              <el-col :span="12">
                <div class="base-info-item">
                  <p class="label">{{ t('commons.role') }}</p>
                  <p class="value" v-if="staticForm.roleNames?.length">
                    <span v-for="roleName in staticForm.roleNames" :key="roleName" class="role">{{
                      roleName
                    }}</span>
                  </p>
                  <p v-else><span>-</span></p>
                </div>
              </el-col>
              <el-col :span="12">
                <div class="base-info-item">
                  <p class="label">{{ t('user.state') }}</p>
                  <p class="value">
                    {{ staticForm.enable ? t('userCenter.enable') : t('userCenter.invalid') }}
                  </p>
                </div>
              </el-col>
            </el-row>
            <el-row>
              <el-col :span="12">
                <div class="base-info-item">
                  <div class="mfa-label">
                    <span class="label">{{ t('setting_mfa.user_enable') }}</span>
                    <div v-if="userMfaBound" class="mfa-bind is-active">
                      <span>{{ t('setting_mfa.bind_ready') }}</span>
                    </div>
                    <div v-else class="mfa-bind">
                      <span>{{ t('setting_mfa.bind_unready') }}</span>
                    </div>
                  </div>
                  <p class="value">
                    {{ staticForm.mfaEnable ? t('commons.enable') : t('setting_mfa.status_0') }}
                  </p>
                </div>
              </el-col>
            </el-row>
          </div>

          <AccountBinding
            v-if="appStore.getXpackValid && staticForm.id"
            class="base-info"
            :account="staticForm.account"
            :name="staticForm.name"
            :origin="staticForm.origin"
          />
        </template>
        <div v-else-if="activeTab === 'updatePwd'" class="base-info">
          <div class="info-title flex-align-center">
            <span class="title">
              {{ t('user.change_password') }}
            </span>
          </div>
          <UpdatePwd></UpdatePwd>
        </div>
        <div v-else-if="activeTab === 'apiKey'" class="base-info">
          <div class="info-title flex-align-center">
            <span class="title"> API Key </span>
          </div>
          <ApiKey></ApiKey>
        </div>
      </div>
    </div>
  </div>
  <UserForm
    ref="userForm"
    :global-mfa-status="globalMfaStatus"
    :user-mfa-bound="userMfaBound"
    @saved="saved"
    @refresh-mfa="refreshMfa"
  ></UserForm>
</template>

<style lang="less" scoped>
.user-center {
  width: 100%;
  flex-direction: column;
  padding-top: 24px;

  .user-center-container {
    display: flex;
    font-family: var(--de-custom_font, 'PingFang');
    font-style: normal;
  }

  .user-tabs {
    width: 200px;
    height: 201px;
    border-radius: 4px;
    background: #fff;
    padding: 16px;

    .list-item_primary {
      padding: 9px 8px;
    }

    .ed-divider {
      margin: 4px 0;
      border-color: rgba(31, 35, 41, 0.15);
    }

    .tabs-title {
      padding-left: 8px;
      color: #8d9199;
      font-family: var(--de-custom_font, 'PingFang');
      font-size: 14px;
      font-style: normal;
      font-weight: 500;
      line-height: 22px;
      height: 40px;
    }
  }

  .user-info {
    margin-left: 16px;
    width: 864px;
    height: 326px;

    .base-info {
      & + .base-info {
        margin-top: 12px;
      }

      padding: 20px 24px 24px 24px;
      border-radius: 4px;
      background: #fff;

      .role {
        & + .role {
          margin-left: 4px;
        }

        display: inline-flex;
        height: 20px;
        padding: 0 6px;
        align-items: center;
        font-size: 12px;
        color: var(--ed-color-primary, #3370ff);
        border-radius: 2px;
        background: var(--ed-color-primary-33, rgba(51, 112, 255, 0.2));
      }

      .info-title {
        .ed-button {
          margin-left: auto;
        }

        .title {
          color: #1f2329;
          font-size: 16px;
          font-weight: 500;
          line-height: 24px;
        }
      }
    }
  }

  .base-info-item {
    margin-top: 16px;
    font-size: 14px;
    font-weight: 400;
    line-height: 22px;
    width: 100%;
    .mfa-label {
      display: flex;
      line-height: 22px;
      align-items: center;
      .label {
        color: #646a73;
      }
      .mfa-bind {
        margin-left: 4px;
        padding: 0 4px;
        line-height: 16px;
        border-radius: 2px;
        background-color: #1f23291a;
        color: #646a73;
        span {
          font-size: 10px;
        }
      }
      .is-active {
        background-color: #34c72433;
        color: #2ca91f;
      }
    }
    .label {
      color: #646a73;
    }

    .value {
      margin-top: 4px;
      color: #1f2329;
    }
  }

  .mr12 {
    margin-top: 12px;
  }
}
</style>
