<script lang="ts" setup>
import { ArrowRight } from '@element-plus/icons-vue'
import userImg from '@/assets/svg/user-img.svg'
import icon_expandDown_filled from '@/assets/svg/icon_expand-down_filled.svg'
import { computed, ref, unref, defineAsyncComponent } from 'vue'
import { Icon } from '@/components/icon-custom'
import { useUserStoreWithOut } from '@/store/modules/user'
import { useAppStoreWithOut } from '@/store/modules/app'
import { logoutApi } from '@/api/login'
import { logoutHandler } from '@/utils/logout'
import { useI18n } from '@/hooks/web/useI18n'
import { useEmitt } from '@/hooks/web/useEmitt'
import AboutPage from '@/views/about/index.vue'
import LangSelector from './LangSelector.vue'
import router from '@/router'
import { useCache } from '@/hooks/web/useCache'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
import { usePermissionStore } from '@/store/modules/permission'
import { useRouter } from 'vue-router_2'
const UcenterHandler = defineAsyncComponent(
  () => import('@/views/component/menu-handler/UcenterHandler.vue')
)
const appearanceStore = useAppearanceStoreWithOut()
const navigateBg = computed(() => appearanceStore.getNavigateBg)
const { wsCache } = useCache()
const userStore = useUserStoreWithOut()
const appStore = useAppStoreWithOut()
const { t } = useI18n()
const { push, resolve } = useRouter()

interface LinkItem {
  id: number
  label: string
  link?: string
  method?: string
}
const permissionStore = usePermissionStore()
const showSystem = ref(false)
const initShowSystem = () => {
  showSystem.value = permissionStore.getRouters.some(route => route.path === '/sys-setting')
}

const linkList = ref([{ id: 5, label: t('common.about'), method: 'toAbout' }] as LinkItem[])
if (!appearanceStore.getShowAbout) {
  linkList.value.splice(0, 1)
}

const inPlatformClient = computed(() => !!wsCache.get('de-platform-client'))

const logout = async () => {
  await logoutApi()
  logoutHandler()
}

const linkLoaded = items => {
  items.forEach(item => linkList.value.push(item))
  linkList.value.sort(compare('id'))
}
const xpackLinkLoaded = items => {
  let len = linkList.value.length
  while (len--) {
    if (linkList.value[len]?.id === 2 && linkList.value[len]?.link === '/modify-pwd/index') {
      linkList.value.splice(len, 1)
    }
  }
  items.forEach(item => linkList.value.push(item))
  if (inPlatformClient.value) {
    len = linkList.value.length
    while (len--) {
      if (linkList.value[len]?.id === 2) {
        linkList.value.splice(len, 1)
      }
    }
  }
  linkList.value.sort(compare('id'))
}

const compare = (property: string) => {
  return (a, b) => a[property] - b[property]
}

const toAbout = () => {
  useEmitt().emitter.emit('open-about-dialog')
}

const executeMethod = (item: LinkItem) => {
  if (item?.method && item.method === 'toAbout') {
    toAbout()
  }
  if (item?.method && item.method === 'toSystemCfg') {
    toSystemCfg()
  }

  if (item.link) {
    router.push(item.link)
  }
}

const name = computed(() => userStore.getName)
const uid = computed(() => userStore.getUid)

const buttonRef = ref()
const popoverRef = ref()

const divLanguageRef = ref()
const popoverLanguageRef = ref()

const openLanguage = () => {
  unref(popoverLanguageRef).popperRef?.delayHide?.()
}

const openPopover = () => {
  unref(popoverRef).popperRef?.delayHide?.()
}
const toSystemCfg = () => {
  const sysMenu = resolve('/sys-setting')
  const kidPath = sysMenu.matched[0].children[0].path
  push(`${sysMenu.path}/${kidPath}`)
}
initShowSystem()
if (showSystem.value) {
  // linkLoaded([{ id: 4, link: '/sys-setting/parameter', label: t('commons.system_setting') }])
  linkLoaded([{ id: 4, label: t('commons.system_setting'), method: 'toSystemCfg' }])
  const desktop = wsCache.get('app.desktop')
  if (!desktop) {
    linkLoaded([{ id: 2, link: '/modify-pwd/index', label: t('user.change_password') }])
  }
}
</script>

<template>
  <div
    class="top-info-container"
    :class="{ 'is-light-top-info': navigateBg && navigateBg === 'light' }"
    ref="buttonRef"
    v-click-outside="openPopover"
  >
    <el-icon class="main-color">
      <Icon name="user-img"><userImg class="svg-icon" /></Icon>
    </el-icon>
    <span class="uname-span">{{ name }}</span>
    <el-icon class="el-icon-animate">
      <Icon name="icon_expand-down_filled"><icon_expandDown_filled class="svg-icon" /></Icon>
    </el-icon>
  </div>
  <el-popover
    ref="popoverRef"
    :virtual-ref="buttonRef"
    trigger="click"
    title=""
    virtual-triggering
    placement="bottom-start"
    popper-class="uinfo-popover"
    width="224"
  >
    <div class="uinfo-container">
      <div class="uinfo-header de-container">
        <span class="uinfo-name" :title="name">{{ name }}</span>
        <span class="uinfo-id">{{ `ID: ${uid}` }}</span>
      </div>
      <el-divider />
      <div class="uinfo-main">
        <div
          class="uinfo-main-item de-container"
          v-for="link in linkList"
          :key="link.id"
          @click="executeMethod(link)"
        >
          <span>{{ link.label }}</span>
        </div>

        <div class="uinfo-main-item de-container">
          <div class="about-parent" ref="divLanguageRef" v-click-outside="openLanguage">
            <span>{{ $t('commons.language') }}</span>
            <el-icon class="el-icon-animate">
              <ArrowRight />
            </el-icon>
          </div>
          <el-popover
            ref="popoverLanguageRef"
            :virtual-ref="divLanguageRef"
            trigger="hover"
            title=""
            virtual-triggering
            placement="left"
            width="224"
            popper-class="language-popover"
          >
            <LangSelector />
          </el-popover>
        </div>
      </div>
      <el-divider />
      <div class="uinfo-footer" v-if="!inPlatformClient">
        <div class="uinfo-main-item de-container" @click="logout">
          <span>{{ t('common.exit_system') }}</span>
        </div>
      </div>
    </div>
  </el-popover>

  <AboutPage />
  <UcenterHandler v-if="appStore.getXpackValid" @loaded="xpackLinkLoaded"></UcenterHandler>
</template>

<style lang="less">
.el-icon-animate {
  width: 12px;
  height: 12px;
  font-size: 14px !important;
}
.is-light-top-info {
  .uname-span {
    font-family: var(--de-custom_font, 'PingFang');
    color: var(--ed-color-black) !important;
  }
  &:hover {
    background-color: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1)) !important;
  }
}
.top-info-container {
  height: 32px;
  display: flex;
  align-items: center;
  border-radius: 6px;
  overflow: hidden;
  margin-left: 10px;
  cursor: pointer;
  &:hover {
    background-color: #1e2738;
  }
  .main-color {
    background: var(--ed-color-primary);
    width: 24px;
    height: 24px;
    border-radius: 50%;
  }
  .uname-span {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    color: rgba(255, 255, 255, 0.8);
  }
  .ed-icon {
    margin: 0 5px;
  }
}
.uinfo-container {
  width: 100%;
  height: 100%;
  .de-container {
    padding: 0 8px 10px;
  }
  .ed-divider--horizontal {
    margin: 0 0 !important;
    color: #1f2329;
    opacity: 0.35;
  }
  .uinfo-header {
    span {
      display: block;
    }
    .uinfo-name {
      font-size: 14px;
      font-weight: 500;
      color: #1f2329;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .uinfo-id {
      font-size: 14px;
      font-weight: 400;
      color: #646a73;
      margin-top: 5px;
    }
  }
  .uinfo-main,
  .uinfo-footer {
    width: 100%;
    padding: 4px;
    .uinfo-main-item {
      width: 100%;
      height: 40px;
      line-height: 40px;
      border-radius: 6px;
      cursor: pointer;
      &:hover {
        background-color: #1f23291a;
      }
      .about-parent {
        display: flex;
        align-items: center;
        justify-content: space-between;
      }
    }
  }
}
.uinfo-popover {
  max-height: 372px;
  .ed-popper__arrow {
    display: none;
  }
  .ed-popover__title {
    display: none;
  }
  padding-left: 0 !important;
  padding-right: 0 !important;
  padding-bottom: 0 !important;
}
.language-popover {
  .ed-popper__arrow {
    display: none;
  }
  padding: 4px !important;
}
</style>
