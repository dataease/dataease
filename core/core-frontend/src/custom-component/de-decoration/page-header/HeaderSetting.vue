<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { COLOR_PANEL } from '@/views/chart/components/editor/util/chart'
import { headerInk } from './headerInk'

defineProps<{ themes: EditorTheme }>()
const { t } = useI18n()
const { curComponent } = storeToRefs(dvMainStoreWithOut())
const snapshot = snapshotStoreWithOut()
const patterns = ['landscape', 'city', 'flow', 'geometry']
const parts = {
  block: ['standard', 'ribbon', 'centered'],
  icon: ['bars', 'trend', 'compass', 'none'],
  motion: ['off', 'glow', 'scan']
}
function updatePart(field: string, value: string) {
  curComponent.value.propValue[field] = value
  save()
}
const save = () => snapshot.recordSnapshotCache('decoration')
const picture = computed(() => curComponent.value.commonBackground)
const pattern = computed({
  get: () =>
    picture.value?.backgroundImageEnable &&
    picture.value.backgroundType === 'outerImage' &&
    picture.value.outerImage
      ? 'library'
      : curComponent.value.propValue.pattern,
  set: value => {
    if (value === 'library') {
      picture.value.backgroundImageEnable = true
      picture.value.backgroundType = 'outerImage'
    } else {
      if (picture.value?.backgroundType === 'outerImage')
        picture.value.backgroundImageEnable = false
      curComponent.value.propValue.pattern = value
    }
  }
})
const saveTone = () => {
  const item = curComponent.value
  if (item?.innerType !== 'DePageHeader') return
  item.style.color1 = headerInk(item.propValue.night)
  save()
}
const saveText = (key: string) => {
  const item = curComponent.value
  if (key === 'title' && item?.propValue?.title) {
    item.name = item.propValue.title
    item.label = item.name
  }
  save()
}
</script>

<template>
  <el-collapse-item :effect="themes" :title="t('ai_authoring.art.header')" name="decoration_style">
    <div v-if="curComponent?.innerType === 'DePageHeader'" class="header-fields">
      <label v-for="key of ['title', 'caption']" :key="key">
        {{ t('ai_authoring.art.' + key) }}
        <el-input
          v-model="curComponent.propValue[key]"
          :maxlength="key === 'title' ? 100 : 64"
          :effect="themes"
          @change="saveText(key)"
        />
      </label>
      <label>
        {{ t('ai_authoring.art.pattern') }}
        <el-select v-model="pattern" :effect="themes" @change="save">
          <el-option
            v-if="picture?.outerImage"
            value="library"
            :label="t('ai_authoring.art.library')"
          />
          <el-option
            v-for="pattern in patterns"
            :key="pattern"
            :value="pattern"
            :label="t('ai_authoring.art.' + pattern)"
          />
        </el-select>
      </label>
      <label v-for="(values, field) in parts" :key="field">
        {{ t('ai_authoring.art.' + field) }}
        <el-select
          :model-value="curComponent.propValue[field] ?? values[0]"
          :effect="themes"
          @change="value => updatePart(field, value)"
        >
          <el-option
            v-for="option in values"
            :key="option"
            :value="option"
            :label="t('ai_authoring.art.' + option)"
          />
        </el-select>
      </label>
      <label v-for="key of ['intensity', 'titleSize']" :key="key">
        {{ t('ai_authoring.art.' + key) }}
        <el-input-number
          v-model="curComponent.propValue[key]"
          :effect="themes"
          :precision="0"
          :min="key === 'intensity' ? 0 : 40"
          :max="key === 'intensity' ? 100 : 180"
          controls-position="right"
          @change="save"
        />
      </label>
      <label v-for="key of ['color0', 'color1']" :key="key">
        {{ t('ai_authoring.art.' + key) }}
        <el-color-picker
          v-model="curComponent.style[key]"
          :predefine="COLOR_PANEL"
          is-custom
          show-alpha
          :trigger-width="100"
          @change="save"
        />
      </label>
      <label v-if="['glow', 'scan'].includes(curComponent.propValue.motion)">
        {{ t('ai_authoring.art.motionPaused') }}
        <el-switch v-model="curComponent.propValue.motionPaused" @change="save" />
      </label>
      <label>
        {{ t('ai_authoring.art.night') }}
        <el-switch v-model="curComponent.propValue.night" @change="saveTone" />
      </label>
    </div>
  </el-collapse-item>
</template>

<style lang="less" scoped>
.header-fields {
  display: grid;
  gap: 12px;
  padding: 8px 14px 14px;
  font-size: 12px;
  label {
    display: grid;
    grid-template-columns: 40% minmax(0, 1fr);
    align-items: center;
    gap: 6px;
    min-width: 0;
  }
  :deep(.ed-input-number) {
    width: 100%;
  }
}
</style>
