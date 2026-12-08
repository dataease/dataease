<script lang="ts" setup>
import { Icon } from '@/components/icon-custom'
import icon_more_outlined from '@/assets/svg/icon_more_outlined.svg'
import type { Placement } from 'element-plus-secondary'

export interface Menu {
  svgName?: string
  label?: string
  command: string
  divided?: boolean
  disabled?: boolean
  disabledTip?: string
}

withDefaults(
  defineProps<{
    menuList: Menu[]
    placement?: Placement
    iconName?: any
    iconSize?: string
    inTable?: boolean
  }>(),
  {
    placement: 'bottom-end',
    iconSize: '16px',
    inTable: false
  }
)

const handleCommand = (command: string | number | object) => {
  emit('handleCommand', command)
}

const emit = defineEmits(['handleCommand'])
</script>

<template>
  <el-dropdown
    popper-class="menu-more_popper"
    :placement="placement"
    :persistent="false"
    trigger="click"
    @command="handleCommand"
  >
    <el-icon class="hover-icon" :class="inTable && 'hover-icon-in-table'" @click.stop>
      <Icon><component class="svg-icon" :is="iconName || icon_more_outlined"></component></Icon>
    </el-icon>
    <template #dropdown>
      <el-dropdown-menu :persistent="false">
        <el-dropdown-item
          :divided="ele.divided"
          :command="ele.command"
          v-for="ele in menuList"
          :key="ele.label"
          :disabled="ele.disabled"
        >
          <el-icon class="handle-icon" :style="{ fontSize: iconSize }" v-if="ele.svgName">
            <Icon><component class="svg-icon" :is="ele.svgName"></component></Icon>
          </el-icon>
          <el-tooltip
            v-if="ele.disabled && ele.disabledTip"
            :content="ele.disabledTip"
            placement="top-start"
          >
            <span class="disabled-menu-label">{{ ele.label }}</span>
          </el-tooltip>
          <template v-else>{{ ele.label }}</template>
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style lang="less">
.menu-more_popper {
  margin-top: -2px !important;
  // 让禁用项的图标和两侧留白也能触发提示。
  .disabled-menu-label::after {
    position: absolute;
    inset: 0;
    content: '';
  }
  .handle-icon {
    color: #646a73;
  }
}
</style>
