import type { AuthoringRoute, AuthoringTaskStep } from '@/api/visualization/authoringTypes'
import type { prepareEditorChange } from './nativeCanvas'

type Change = ReturnType<typeof prepareEditorChange>
export type SpecialistStep = Extract<
  AuthoringTaskStep,
  'compose' | 'filters' | 'interactions' | 'style'
>
export interface TaskRun {
  remaining: number
  active?: SpecialistStep
  followUps: SpecialistStep[]
}

const supported = new Set<AuthoringTaskStep>([
  'sources',
  'create',
  'compose',
  'filters',
  'interactions',
  'style',
  'arrange',
  'check'
])

// The server compiles operations and their dependencies. The editor verifies that the
// sequence can execute locally and never dispatches a model-provided tool name.
export function startTasks(route: AuthoringRoute, invalid: () => never): TaskRun | undefined {
  const plan = route.taskPlan
  if (!plan) return
  const { steps, maxExecutions, operations } = plan
  const first = steps[1]?.kind
  if (
    steps[0]?.kind !== 'sources' ||
    !first ||
    first === 'check' ||
    first === 'arrange' ||
    first === 'sources' ||
    !Number.isInteger(maxExecutions) ||
    maxExecutions < steps.length - 1 ||
    maxExecutions > steps.length + 2 ||
    steps.some(({ kind, dependsOn }, i) => {
      if (i === 0) return dependsOn.length !== 0
      const previous = steps[i - 1].kind
      return (
        !supported.has(kind) ||
        steps.slice(0, i).some(step => step.kind === kind) ||
        previous === 'check' ||
        (previous === 'arrange' && kind !== 'check') ||
        (i !== 1 && (kind === 'create' || kind === 'compose')) ||
        dependsOn.length !== 1 ||
        dependsOn[0] !== previous
      )
    }) ||
    (first === 'create'
      ? route.action !== 'create' ||
        !operations.includes('create') ||
        steps.some(step => ['compose', 'filters', 'arrange'].includes(step.kind))
      : route.action !== 'layout' || route.specialist !== first || route.delivery !== 'preview') ||
    !!route.rearrange !== steps.some(step => step.kind === 'arrange') ||
    !!route.review !== steps.some(step => step.kind === 'check')
  )
    return invalid()
  const followUps = steps
    .slice(2)
    .flatMap(({ kind }) =>
      kind === 'filters' || kind === 'interactions' || kind === 'style' ? [kind] : []
    )
  return {
    remaining: maxExecutions,
    active: first === 'create' ? undefined : first,
    followUps
  }
}

export function canStyleReadings(route?: AuthoringRoute) {
  // A create step already owns data, queries and layout. A redundant task wrapper
  // must not disable labels. Never overwrite an explicit styling step.
  return !route?.taskPlan?.operations.includes('style')
}

// Each step works on an isolated copy. Preserve the original creation keys, deletions and
// calculation requests so applying the final preview requires exactly one editor snapshot.
export function mergeTaskChange(base: Change, next: Change): Change {
  const union = (left: string[], right: string[]) => [...new Set([...left, ...right])]
  const calculations = (change: Change) =>
    change.calcIds ?? (change.refresh === 'calcData' ? change.affectedIds : [])
  const calcIds = union(calculations(base), calculations(next))
  return {
    ...next,
    componentIds: { ...base.componentIds, ...next.componentIds },
    affectedIds: union(base.affectedIds, next.affectedIds),
    removedIds: union(base.removedIds, next.removedIds),
    skippedIds: union(base.skippedIds, next.skippedIds),
    calcIds,
    refresh: calcIds.length ? 'calcData' : 'renderChart'
  }
}
