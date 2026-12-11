interface ConditionDisplayNameEntry {
  name?: unknown
}

export const resolveConditionDisplayName = (
  condition: ConditionDisplayNameEntry | null | undefined,
  conditions: readonly (ConditionDisplayNameEntry | null | undefined)[],
  unnamed: string
) => {
  const name = typeof condition?.name === 'string' ? condition.name.trim() : ''
  if (name) return name
  return `${unnamed}${Math.max(0, conditions.indexOf(condition)) + 1}`
}
