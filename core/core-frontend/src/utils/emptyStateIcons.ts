import notFound from '@/assets/svg/empty-state/404.svg?url'
import addComponent from '@/assets/svg/empty-state/add-component.svg?url'
import component from '@/assets/svg/empty-state/component.svg?url'
import distributedTracing from '@/assets/svg/empty-state/distributed-tracing.svg?url'
import error from '@/assets/svg/empty-state/error.svg?url'
import loadFailed from '@/assets/svg/empty-state/load-failed.svg?url'
import maintenance from '@/assets/svg/empty-state/maintenance.svg?url'
import networkError from '@/assets/svg/empty-state/network-error.svg?url'
import noData from '@/assets/svg/empty-state/no-data.svg?url'
import noPermission from '@/assets/svg/empty-state/no-permission.svg?url'
import noResults from '@/assets/svg/empty-state/no-results.svg?url'
import relateTable from '@/assets/svg/empty-state/relate-table.svg?url'
import selectLeftDashboard from '@/assets/svg/empty-state/select-left-dashboard.svg?url'
import selectLeftResource from '@/assets/svg/empty-state/select-left-resource.svg?url'
import selectTable from '@/assets/svg/empty-state/select-table.svg?url'
import success from '@/assets/svg/empty-state/success.svg?url'

export const emptyStateIcons = {
  404: notFound,
  'add-component': addComponent,
  component,
  'distributed-tracing': distributedTracing,
  error,
  'load-failed': loadFailed,
  maintenance,
  'network-error': networkError,
  'no-data': noData,
  'no-permission': noPermission,
  'no-results': noResults,
  'relate-table': relateTable,
  'select-left-dashboard': selectLeftDashboard,
  'select-left-resource': selectLeftResource,
  'select-table': selectTable,
  success
} as const

export type EmptyStateIconName = keyof typeof emptyStateIcons
