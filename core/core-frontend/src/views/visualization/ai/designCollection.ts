import { computed, ref, watch, type Ref } from 'vue'
import { uuid } from 'vue-uuid'
import {
  designCases,
  type AuthoringPlan,
  type DesignCase,
  type DesignProfile,
  type PageGoal
} from '@/api/visualization/authoringTypes'

export interface DesignRecipe {
  designCase: DesignCase
  style?: DesignProfile
}
interface Favorite extends DesignRecipe {
  id: string
}

export const swatches: Record<DesignCase, string[]> = {
  civic: ['#0A1D33', '#2CD6EB', '#336FEB', '#F8BD63'],
  executive: ['#132E56', '#348CFF', '#21BEAF', '#A897FF'],
  command: ['#0D1529', '#44E4C4', '#4799ED', '#FF9251'],
  regions: ['#E5F2FD', '#1D64B9', '#36B5DB', '#75D5CB'],
  showcase: ['#252043', '#AE8CFF', '#FFB65F', '#FFF1D6'],
  concise: ['#F4F7FB', '#3876EB', '#22B9A6', '#88ADFA'],
  analytical: ['#E3EDF5', '#276983', '#3089BA', '#37B6AA']
}

function enumValue<T extends string>(value: T | undefined, values: readonly T[]): T | undefined {
  return value && values.includes(value) ? value : undefined
}
function weights(values: number[] | undefined, limit: number, max: number) {
  if (!Array.isArray(values) || !values.length || values.length > limit) return
  if (values.every(n => Number.isInteger(n) && n > 0 && n <= max)) return [...values]
}

// Project instead of serializing the source object. Even a modified local entry
// can only supply visual enums, small integer proportions and hex colors.
export function cleanStyle(style: DesignProfile): DesignProfile {
  return {
    theme: enumValue(style.theme, ['dark', 'light']),
    density: enumValue(style.density, ['airy', 'balanced', 'dense']),
    focus: enumValue(style.focus, ['left', 'center', 'right', 'top', 'balanced']),
    heading: enumValue(style.heading, ['left', 'center', 'minimal']),
    surface: enumValue(style.surface, ['flat', 'outlined', 'soft', 'glass']),
    decoration: enumValue(style.decoration, ['none', 'lines', 'gradient', 'illustration']),
    bands: weights(style.bands, 6, 8),
    widths: weights(style.widths, 8, 100),
    palette: Array.isArray(style.palette)
      ? style.palette.filter(c => typeof c === 'string' && /^#[0-9a-f]{6}$/i.test(c)).slice(0, 5)
      : undefined
  }
}

function proportions(plan: AuthoringPlan) {
  const rows = plan.design?.report?.rows
  if (rows?.length) {
    const main = rows.find(row => row.some(panel => panel.kind === 'feature')) ?? rows[0]
    return { bands: rows.map(row => row.length), widths: main.map(panel => panel.weight) }
  }
  const groups = new Map<number, number[]>()
  let focus: number | undefined
  for (const { slot } of plan.charts) {
    if (!slot || slot.overlay) continue
    if (slot.focus) focus = slot.row
    groups.set(slot.row, [...(groups.get(slot.row) ?? []), slot.weight])
  }
  const sorted = [...groups.keys()].sort((a, b) => a - b)
  return {
    bands: sorted.map(row => groups.get(row)?.length ?? 0),
    widths: groups.get(focus ?? sorted[0])
  }
}

export function recipeFrom(
  plan: AuthoringPlan,
  goal?: PageGoal,
  selected?: Partial<DesignRecipe>
): DesignRecipe {
  const design = plan.design
  const report = !!design?.report
  const style = selected?.style
  const designCase = goal?.designCase ?? selected?.designCase ?? (report ? 'civic' : 'concise')
  const palette = style?.palette?.length ? style.palette : swatches[designCase]
  const illustrated = !!(plan.illustration || design?.asset || design?.effects?.backdrop)
  const density = style?.density ?? 'balanced'
  const focus = style?.focus ?? (design?.composition === 'feature' ? 'top' : 'balanced')
  const decoration = style?.decoration ?? 'none'
  return {
    designCase,
    style: cleanStyle({
      ...style,
      ...proportions(plan),
      theme: plan.theme === 'keep' ? style?.theme : plan.theme === 'dark' ? 'dark' : 'light',
      density: report ? 'dense' : density,
      heading: design?.effects?.block === 'centered' ? 'center' : design ? 'left' : 'minimal',
      focus: report ? 'center' : focus,
      surface: report ? 'outlined' : style?.surface,
      decoration: illustrated ? 'illustration' : decoration,
      palette: [
        ...new Set(
          [palette[0], design?.accent, ...palette].filter((color): color is string => !!color)
        )
      ]
    })
  }
}

const limit = 16
const same = (a: DesignRecipe, b: DesignRecipe) =>
  a.designCase === b.designCase && JSON.stringify(a.style) === JSON.stringify(b.style)

export function useDesignCollection(scope: Ref<string>) {
  const entries = ref<Favorite[]>([])
  const selected = ref<DesignRecipe & { id?: string }>()
  const automatic = ref(false)
  function follow() {
    selected.value = undefined
    automatic.value = true
  }
  function clearChoice() {
    selected.value = undefined
    automatic.value = false
  }
  const pinned = ref<string>()
  const failure = ref<'full' | 'storage'>()
  const key = computed(() => (scope.value ? 'de.design.collection.v1:' + scope.value : ''))
  const favorite = computed(() => entries.value.find(item => item.id === pinned.value))
  const current = computed(() => selected.value ?? (automatic.value ? undefined : favorite.value))
  watch(
    key,
    storage => {
      entries.value = []
      clearChoice()
      pinned.value = failure.value = undefined
      if (!storage) return
      try {
        const data = JSON.parse(localStorage.getItem(storage) || '{}')
        if (!Array.isArray(data?.entries)) return
        const saved: Favorite[] = []
        for (const item of data.entries.slice(0, limit)) {
          if (
            !item?.style ||
            !designCases.includes(item.designCase) ||
            typeof item.id !== 'string' ||
            !/^[0-9a-f-]{36}$/.test(item.id) ||
            saved.some(x => x.id === item.id)
          )
            continue
          saved.push({ id: item.id, designCase: item.designCase, style: cleanStyle(item.style) })
        }
        entries.value = saved
        pinned.value = saved.find(item => item.id === data.pinned)?.id
      } catch {
        failure.value = 'storage'
      }
    },
    { immediate: true, flush: 'sync' }
  )

  function persist(next: Favorite[], pin?: string) {
    failure.value = undefined
    try {
      if (!key.value) throw Error()
      if (next.length)
        localStorage.setItem(key.value, JSON.stringify({ entries: next, pinned: pin }))
      else localStorage.removeItem(key.value)
      entries.value = next
      pinned.value = pin
      return true
    } catch {
      failure.value = 'storage'
      return false
    }
  }
  function find(recipe: DesignRecipe) {
    return entries.value.find(entry => same(entry, recipe))
  }
  function save(recipe: DesignRecipe) {
    if (find(recipe)) return
    if (entries.value.length >= limit) {
      failure.value = 'full'
      return
    }
    const entry = {
      id: uuid.v4(),
      designCase: recipe.designCase,
      style: cleanStyle(recipe.style ?? {})
    }
    persist([entry, ...entries.value], pinned.value)
  }
  function remove(id: string) {
    const next = entries.value.filter(item => item.id !== id)
    if (persist(next, pinned.value === id ? undefined : pinned.value) && selected.value?.id === id)
      clearChoice()
  }
  function pin(id: string) {
    if (
      entries.value.some(entry => entry.id === id) &&
      persist(entries.value, pinned.value === id ? undefined : id)
    )
      automatic.value = false
  }
  return {
    follow,
    clearChoice,
    entries,
    pinned,
    current,
    selected,
    failure,
    save,
    find,
    remove,
    pin
  }
}
