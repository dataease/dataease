<script setup lang="ts">
import { computed, ref } from 'vue'
import { defaults } from './model'
const props = defineProps<{
  rows: string[][]
  index: number
  name: string
  formatValue: (value: unknown) => unknown
  config: typeof defaults.trend
  scale: number
}>()
const hover = ref(-1)
const cursor = ref({ left: '', top: '', transform: '' })
const active = computed(() => (props.config.tooltip ? props.rows[hover.value] : undefined))
function periodIndex(row: string[]) {
  const [year, month, day] = row[0].split(/[-/]/).map(Number)
  if (!month) return year
  return day ? Date.UTC(year, month - 1, day) / 86400000 : year * 12 + month
}
const paths = computed(() => {
  const points = props.rows.map(row =>
    row[props.index] == null || row[props.index] === '' ? null : Number(row[props.index])
  )
  const bars = props.config.kind === 'bar'
  let min = bars ? 0 : Infinity,
    max = bars ? 0 : -Infinity
  for (const value of points)
    if (value !== null) {
      min = Math.min(min, value)
      max = Math.max(max, value)
    }
  const y = (v: number) => (max === min ? 25 : 47 - ((v - min) * 44) / (max - min))
  const width = 200 / points.length
  const baseline = y(0)
  let line = '',
    area = '',
    columns = '',
    start = -1,
    last = 0
  points.forEach((v, i) => {
    if (v === null) return
    const x = width * (i + 0.5)
    const h = y(v)
    if (bars) {
      columns +=
        'M' +
        (x - width * 0.34) +
        ' ' +
        baseline +
        'V' +
        h +
        'h' +
        width * 0.68 +
        'V' +
        baseline +
        'Z'
      return
    }
    if (start === -1) start = x
    const cmd = (x === start ? 'M' : 'L') + x + ' ' + h
    line += cmd
    area += cmd
    last = x
    // 服务端只返回有数据的日期，缺少周期时断开折线，不补零
    if (points[i + 1] == null || periodIndex(props.rows[i + 1]) - periodIndex(props.rows[i]) > 1) {
      if (start === last) line += 'h.01'
      area += 'V49H' + start + 'Z'
      start = -1
    }
  })
  return { line, area, columns, width, points, y }
})
function move(e: PointerEvent) {
  if (!props.config.tooltip) return
  const box = (e.currentTarget as HTMLElement).getBoundingClientRect()
  const left = e.clientX > window.innerWidth / 2
  const above = e.clientY > window.innerHeight / 2
  cursor.value = {
    left: e.clientX + (left ? -12 : 12) + 'px',
    top: e.clientY + (above ? -12 : 12) + 'px',
    transform: 'translate(' + (left ? '-100%' : '0') + ',' + (above ? '-100%' : '0') + ')'
  }
  hover.value = Math.min(
    props.rows.length - 1,
    Math.floor(((e.clientX - box.left) / box.width) * props.rows.length)
  )
}
</script>
<template>
  <div
    class="mb-trend"
    :style="{ height: config.height * scale + 'px', color: config.color }"
    @pointermove="move"
    @pointerleave="hover = -1"
  >
    <svg viewBox="0 0 200 50" preserveAspectRatio="none" width="100%" height="100%">
      <path v-if="config.kind === 'area'" :d="paths.area" fill="currentColor" opacity=".14" />
      <path v-if="config.kind === 'bar'" :d="paths.columns" fill="currentColor" />
      <path
        v-else
        :d="paths.line"
        fill="none"
        stroke="currentColor"
        stroke-width="1.7"
        stroke-linecap="round"
        stroke-linejoin="round"
        vector-effect="non-scaling-stroke"
      />
      <path
        v-if="active"
        :d="'M' + paths.width * (hover + 0.5) + ' 0V50'"
        stroke="currentColor"
        stroke-dasharray="3 2"
      />
    </svg>
    <i
      v-if="active && paths.points[hover] != null"
      class="mb-marker"
      :style="{
        left: ((hover + 0.5) * paths.width) / 2 + '%',
        top: paths.y(paths.points[hover]) * 2 + '%'
      }"
    />
    <teleport v-if="active" to="body">
      <div role="tooltip" class="mb-trend-tip" :style="cursor">
        <div>{{ active[0] }}</div>
        <div class="mb-tip-row">
          <i :style="{ background: config.color }" />
          <span>{{ name }}</span>
          <b>{{
            active[index] == null || active[index] === '' ? '—' : formatValue(active[index])
          }}</b>
        </div>
      </div>
    </teleport>
  </div>
</template>
<style scoped>
.mb-trend {
  position: relative;
  width: 100%;
  min-width: 0;
}

.mb-marker {
  position: absolute;
  width: 8px;
  height: 8px;
  pointer-events: none;
  background: currentcolor;
  border: 2px solid white;
  border-radius: 50%;
  transform: translate(-50%, -50%);
  box-shadow: 0 1px 5px #1f232933;
}

.mb-trend-tip {
  position: fixed;
  z-index: 4000;
  max-width: min(360px, calc(50vw - 20px));
  padding: 8px 12px;
  font-size: 12px;
  line-height: 1.5;
  color: #1f2329;
  pointer-events: none;
  background: rgb(255 255 255 / 96%);
  border-radius: 6px;
  box-shadow: 0 4px 16px rgb(0 0 0 / 14%);
  box-sizing: border-box;
  overflow-wrap: anywhere;
}

.mb-tip-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.mb-tip-row i {
  flex: none;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.mb-tip-row b {
  margin-left: 12px;
  font-weight: 600;
}
</style>
