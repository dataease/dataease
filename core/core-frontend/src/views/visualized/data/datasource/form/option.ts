import { useI18n } from '@/hooks/web/useI18n'
import { isDesktop } from '@/utils/ModelUtil'
const { t } = useI18n()

export const dsTypes = [
  {
    type: 'db2',
    name: 'Db2',
    catalog: 'OLTP',
    extraParams: ''
  },
  {
    type: 'mysql',
    name: 'MySQL',
    catalog: 'OLTP',
    extraParams:
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  },
  {
    type: 'TiDB',
    name: 'TiDB',
    catalog: 'OLTP',
    extraParams:
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  },
  {
    type: 'impala',
    name: 'Apache Impala',
    catalog: 'OLAP',
    extraParams: 'AuthMech=0'
  },
  {
    type: 'mariadb',
    name: 'MariaDB',
    catalog: 'OLTP',
    extraParams:
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  },
  {
    type: 'doris',
    name: 'Apache Doris',
    catalog: 'OLAP',
    extraParams:
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  },
  {
    type: 'es',
    name: 'Elasticsearch',
    catalog: 'OLAP',
    extraParams: ''
  },
  {
    type: 'StarRocks',
    name: 'StarRocks',
    catalog: 'OLAP',
    extraParams:
      'characterEncoding=UTF-8&connectTimeout=5000&useSSL=false&allowPublicKeyRetrieval=true'
  },
  {
    type: 'pg',
    name: 'PostgreSQL',
    catalog: 'OLTP',
    extraParams: ''
  },
  {
    type: 'kingbase',
    name: 'Kingbase',
    catalog: 'OLTP',
    extraParams: ''
  },
  {
    type: 'gbase8c',
    name: 'GBase 8c',
    catalog: 'OLTP',
    extraParams: 'sslmode=require&connectTimeout=10'
  },
  {
    type: 'gaussdb',
    name: 'GaussDB',
    catalog: 'OLTP',
    extraParams: ''
  },
  {
    type: 'sqlServer',
    name: 'SQL Server',
    catalog: 'OLTP',
    extraParams: ''
  },
  {
    type: 'oracle',
    name: 'Oracle',
    catalog: 'OLTP',
    extraParams: '',
    charset: [
      'Default',
      'GBK',
      'BIG5',
      'ISO-8859-1',
      'UTF-8',
      'UTF-16',
      'CP850',
      'EUC_JP',
      'EUC_KR'
    ],
    targetCharset: ['Default', 'GBK', 'UTF-8']
  },
  {
    type: 'mongo',
    name: 'Mongodb-BI',
    catalog: 'OLTP',
    extraParams: 'rebuildschema=true&authSource=admin'
  },
  {
    type: 'ck',
    name: 'ClickHouse',
    catalog: 'OLAP',
    extraParams: ''
  },
  {
    type: 'redshift',
    name: 'AWS Redshift',
    catalog: 'DL',
    extraParams: ''
  },
  ...(isDesktop()
    ? [
        {
          type: 'h2',
          name: 'H2',
          catalog: 'OLTP',
          extraParams: ''
        }
      ]
    : []),
  {
    type: 'API',
    name: 'API',
    catalog: 'OTHER',
    extraParams: ''
  },
  {
    type: 'Excel',
    name: t('common.local_excel'),
    catalog: 'LOCAL',
    extraParams: ''
  },
  {
    type: 'ExcelRemote',
    name: t('common.remote_excel'),
    catalog: 'LOCAL',
    extraParams: ''
  }
]

export const typeList = ['OLTP', 'OLAP', 'DL', 'OTHER', 'LOCAL']
export const nameMap = {
  OLTP: 'OLTP',
  OLAP: 'OLAP',
  DL: t('datasource.dl'),
  OTHER: t('data_source.api_data'),
  LOCAL: t('datasource.local_file')
}

export interface Configuration {
  dataBase: string
  jdbc?: string
  jdbcUrl: string
  urlType: string
  connectionType: string
  schema: string
  extraParams: string
  username: string
  password: string
  host: string
  authMethod: string
  port: string
  sslCA: string
  sslCert: string
  sslKey: string
  initialPoolSize: string
  minPoolSize: string
  maxPoolSize: string
  queryTimeout: string
  useSSH: boolean
  sshHost: string
  sshPort: string
  sshUserName: string
  sshType: string
  sshPassword: string
}

export interface ApiConfiguration {
  id: string
  name: string
  type: string
  deTableName: string
  method: string
  copy: boolean
  url: string
  status: string
  useJsonPath: boolean
  serialNumber: number
}

export interface SyncSetting {
  id: string
  updateType: string
  syncRate: string
  simpleCronValue: number
  simpleCronType: string
  startTime: number
  endTime: number
  endLimit: string
  cron: string
}

export interface Node {
  name: string
  createBy: string
  creator: string
  copySourceId?: string | number
  copy: boolean
  createTime: string
  id: number | string
  size: number
  description: string
  type: string
  nodeType: string
  fileName: string
  syncSetting?: SyncSetting
  editType?: number
  configuration?: Configuration
  apiConfiguration?: ApiConfiguration[]
  paramsConfiguration?: ApiConfiguration[]
  weight?: number
  lastSyncTime?: number | string
}
