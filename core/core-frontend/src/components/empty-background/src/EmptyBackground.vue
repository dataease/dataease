<script lang="ts" setup>
import { PropType } from 'vue'
import { emptyStateIcons, EmptyStateIconName } from '@/utils/emptyStateIcons'

type LegacyImgType = 'input' | 'select' | 'table' | 'none' | 'noneWhite' | 'tree' | 'error'

type EmptyImgType = LegacyImgType | EmptyStateIconName

defineProps({
  imgType: {
    type: String as PropType<EmptyImgType>,
    default: 'table'
  },
  imageSize: {
    type: Number,
    default: 125
  },
  description: {
    type: String,
    default: ''
  }
})

const legacyImgTypeMap: Partial<Record<LegacyImgType, EmptyStateIconName>> = {
  input: 'no-results',
  select: 'select-left-resource',
  table: 'no-data',
  none: 'no-data',
  noneWhite: 'no-data',
  tree: 'no-results'
}

const getAssetsFile = (type: EmptyImgType) => {
  const iconName = legacyImgTypeMap[type as LegacyImgType] ?? (type as EmptyStateIconName)
  return emptyStateIcons[iconName] ?? emptyStateIcons['no-data']
}
</script>

<template>
  <el-empty
    class="empty-info"
    :imageSize="imageSize"
    :description="description"
    :image="getAssetsFile(imgType)"
  >
    <slot></slot>
  </el-empty>
</template>

<style lang="less" scoped>
.empty-info {
  height: 100%;
}
:deep(.ed-empty__description) {
  margin-top: 8px;
  text-align: center;

  p {
    color: var(--N600, #646a73);
    /* 正文-字号 14，行高 22，字重适中（Regular），用于列表Feed会话 */
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-style: normal;
    font-weight: 400;
    line-height: 22px;
  }
}
</style>
