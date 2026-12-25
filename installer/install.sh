#!/bin/bash

INSTALL_TYPE='install'
title_count=1

CURRENT_DIR=$(
   cd "$(dirname "$0")"
   pwd
)

function log() {
   echo -e "${1}" 2>&1 | tee -a ${CURRENT_DIR}/install.log
}

function log_title () {
   log "${title_count}. ${1}"
   let title_count++
}

function log_content () {
   log "\t${1}"
}

function prop {
   [ -f "$1" ] && grep -P "^\s*[^#]?${2}=.*$" "$1" | cut -d'=' -f2
}

# ==================== 数据库类型相关 ====================
# 根据数据库类型设置默认端口、默认 JDBC 参数、驱动 jar
function db_defaults() {
   case "$1" in
      mysql)
         DB_DEFAULT_PORT=3306
         DB_DEFAULT_PARAMS="autoReconnect=false&useUnicode=true&characterEncoding=UTF-8&characterSetResults=UTF-8&zeroDateTimeBehavior=convertToNull&useSSL=false&allowPublicKeyRetrieval=true"
         DB_DRIVER_PATTERN="mariadb-java-client-*.jar"
         ;;
      pg)
         DB_DEFAULT_PORT=5432
         DB_DEFAULT_PARAMS="connectTimeout=10"
         DB_DRIVER_PATTERN="postgresql-*.jar"
         ;;
      gaussdb)
         DB_DEFAULT_PORT=5432
         DB_DEFAULT_PARAMS="sslmode=disable&connectTimeout=10"
         DB_DRIVER_PATTERN="gaussdb*.jar"
         ;;
      oracle)
         DB_DEFAULT_PORT=1521
         DB_DEFAULT_PARAMS="useUnicode=true&characterEncoding=UTF-8"
         DB_DRIVER_PATTERN="ojdbc[0-9]*.jar"
         ;;
      dm)
         DB_DEFAULT_PORT=5236
         DB_DEFAULT_PARAMS="charset=UTF-8&loginTimeout=10&connectTimeout=10000"
         DB_DRIVER_PATTERN="DmJdbcDriver*.jar"
         ;;
      kingbase)
         DB_DEFAULT_PORT=54321
         DB_DEFAULT_PARAMS="connectTimeout=10"
         DB_DRIVER_PATTERN="kingbase[0-9]*.jar"
         ;;
      sqlserver)
         DB_DEFAULT_PORT=1433
         DB_DEFAULT_PARAMS="encrypt=false"
         DB_DRIVER_PATTERN="mssql-jdbc-*.jar"
         ;;
      greatsql)
         DB_DEFAULT_PORT=3306
         DB_DEFAULT_PARAMS="autoReconnect=false&useUnicode=true&characterEncoding=UTF-8&characterSetResults=UTF-8&zeroDateTimeBehavior=convertToNull&useSSL=false&allowPublicKeyRetrieval=true"
         DB_DRIVER_PATTERN="mariadb-java-client-*.jar"
         ;;
      *)
         DB_DEFAULT_PORT=3306
         DB_DEFAULT_PARAMS=""
         DB_DRIVER_PATTERN=""
         ;;
   esac
}

# 只调整数据库 profile，保留其他 profile 的顺序，避免丢失用户的额外配置。
function set_database_profile() {
   local profile result="" database_profile_set=false
   local profiles=()
   IFS=',' read -r -a profiles <<< "${DE_SPRING_PROFILE:-}"
   for profile in "${profiles[@]}"; do
      profile="${profile#"${profile%%[![:space:]]*}"}"
      profile="${profile%"${profile##*[![:space:]]}"}"
      case "$profile" in
         mysql|pg|oracle|dm|kingbase|sqlserver|greatsql|gaussdb)
            [[ "$database_profile_set" == true ]] && continue
            profile="$DE_DB_TYPE"
            database_profile_set=true
            ;;
         '') continue ;;
      esac
      result="${result:+${result},}${profile}"
   done
   if [[ "$database_profile_set" == false ]]; then
      result="${DE_DB_TYPE}${result:+,${result}}"
   fi
   export DE_SPRING_PROFILE="$result"
}

# 读取失败时立即停止，不能把 EOF 当成接受默认值后继续安装。
function read_db_input() {
   if ! IFS= read -r "$@"; then
      printf '\n[错误] 数据库配置输入已中断，安装停止。\n' >&2
      exit 1
   fi
}

# 询问外部数据库连接信息，确认后才更新安装配置。
function prompt_db_connection() {
   local answer host port username password database schema params
   while true; do
      printf '请逐项输入，每次回车确认一项，避免一次粘贴多行连接信息。\n'
      read_db_input -p "请输入数据库地址 [localhost]: " answer
      host="${answer:-localhost}"
      while true; do
         read_db_input -p "请输入数据库端口 [${DB_DEFAULT_PORT}]: " answer
         port="${answer:-$DB_DEFAULT_PORT}"
         if [[ "$port" =~ ^[0-9]{1,5}$ ]] && (( 10#$port >= 1 && 10#$port <= 65535 )); then
            port=$((10#$port))
            break
         fi
         printf '端口必须是 1-65535 范围内的整数，请重新输入。\n'
      done
      read_db_input -p "请输入数据库用户名 [root]: " answer
      username="${answer:-root}"
      read_db_input -s -p "请输入数据库密码: " password
      printf '\n'
      read_db_input -p "请输入数据库名 [dataease]: " answer
      database="${answer:-dataease}"
      read_db_input -p "请输入数据库 schema（MySQL/GreatSQL 可留空）: " schema
      read_db_input -p "请输入 JDBC 连接参数 [${DB_DEFAULT_PARAMS}]: " answer
      params="${answer:-$DB_DEFAULT_PARAMS}"

      printf '\n请核对外部数据库配置：\n'
      printf '  类型：%s\n  地址：%s\n  端口：%s\n  用户名：%s\n  数据库名：%s\n  schema：%s\n' \
         "$DE_DB_TYPE" "$host" "$port" "$username" "$database" "${schema:-（空）}"
      if [[ -n "$password" ]]; then
         printf '  密码：已设置\n'
      else
         printf '  密码：未设置（空密码）\n'
      fi
      # 自定义 JDBC 参数可能包含凭据，不在确认信息或日志中回显。
      if [[ "$params" == "$DB_DEFAULT_PARAMS" ]]; then
         printf '  JDBC 参数：使用默认值\n'
      else
         printf '  JDBC 参数：已设置自定义值\n'
      fi
      while true; do
         read_db_input -p "确认使用以上配置？[y/N]（回车重新输入）: " answer
         case "$answer" in
            [yY]|[yY][eE][sS])
               DE_DB_HOST="$host"
               DE_DB_PORT="$port"
               DE_DB_USER="$username"
               DE_DB_PASSWORD="$password"
               DE_DB_DATABASE="$database"
               DE_DB_SCHEMA="$schema"
               DE_DB_PARAMS="$params"
               return
               ;;
            ''|[nN]|[nN][oO]) break ;;
            *) printf '请输入 y 确认，或输入 n 重新填写。\n' ;;
         esac
      done
   done
}

# 询问运行数据库类型（仅全新安装）
function prompt_database_config() {
   # 升级安装不允许切换数据库
   [[ $INSTALL_TYPE == 'upgrade' ]] && return
   # 非交互模式（无 TTY）直接使用 install.conf 配置
   [[ ! -t 0 ]] && return

   log_title "选择运行数据库"
   echo -e "请选择 DataEase 运行数据库类型："
   echo -e "  1) MySQL"
   echo -e "  2) PostgreSQL"
   echo -e "  3) Oracle"
   echo -e "  4) DM (达梦)"
   echo -e "  5) Kingbase (人大金仓)"
   echo -e "  6) SQLServer"
   echo -e "  7) GreatSQL"
   echo -e "  8) GaussDB (华为 GaussDB，PostgreSQL 兼容，UTF8)"
   local answer
   read_db_input -p "请输入序号 [1-8]，默认 1 (MySQL): " answer
   case "${answer:-1}" in
      2) DE_DB_TYPE=pg ;;
      3) DE_DB_TYPE=oracle ;;
      4) DE_DB_TYPE=dm ;;
      5) DE_DB_TYPE=kingbase ;;
      6) DE_DB_TYPE=sqlserver ;;
      7) DE_DB_TYPE=greatsql ;;
      8) DE_DB_TYPE=gaussdb ;;
      *) DE_DB_TYPE=mysql ;;
   esac

   if [[ "$DE_DB_TYPE" == "mysql" ]]; then
      read_db_input -p "是否使用 DataEase 内置 MySQL？[Y/n]（默认内置）: " answer
      case "${answer:-Y}" in
         [nN]|[nN][oO]) DE_EXTERNAL_DB=true ;;
         *) DE_EXTERNAL_DB=false ;;
      esac
   else
      DE_EXTERNAL_DB=true
   fi

   db_defaults "$DE_DB_TYPE"

   if [[ "$DE_EXTERNAL_DB" == "true" ]]; then
      log_content "配置外部数据库连接信息"
      prompt_db_connection
   fi

   export DE_DB_TYPE DE_EXTERNAL_DB DE_DB_HOST DE_DB_PORT DE_DB_DATABASE DE_DB_SCHEMA \
          DE_DB_USER DE_DB_PASSWORD DE_DB_PARAMS DE_SPRING_PROFILE

   log_content "数据库类型: ${DE_DB_TYPE}, 使用外置数据库: ${DE_EXTERNAL_DB}"
}

# 同类 JPA 驱动只保留安装包版本，避免新旧 jar 同时被加载。
function copy_db_driver() {
   db_defaults "$DE_DB_TYPE"
   if [[ -z "$DB_DRIVER_PATTERN" ]]; then
      log_content "[错误] ${DE_DB_TYPE} 未配置驱动类型"
      return 1
   fi
   local drivers_folder="${CURRENT_DIR}/drivers"
   [[ -d "$drivers_folder" ]] || drivers_folder="${CURRENT_DIR}/../drivers"
   local driver_source driver_file
   local driver_sources=()
   # 模式刻意不加引号，以匹配版本变化；目录仍保留引号以支持空格。
   for driver_file in "$drivers_folder"/$DB_DRIVER_PATTERN; do
      [[ -f "$driver_file" ]] && driver_sources+=("$driver_file")
   done
   if [[ ${#driver_sources[@]} -ne 1 ]]; then
      log_content "[错误] 安装包必须包含唯一的 ${DE_DB_TYPE} 驱动（${DB_DRIVER_PATTERN}），实际找到 ${#driver_sources[@]} 个"
      return 1
   fi
   [[ "${1:-}" == "--check" ]] && return 0
   driver_source="${driver_sources[0]}"
   local driver_name="${driver_source##*/}"
   local driver_target="${DE_RUN_BASE}/data/driver"
   local staged_driver
   mkdir -p "$driver_target" || return 1
   staged_driver=$(mktemp "$driver_target/.jpa-driver.XXXXXX") || return 1
   # 完整复制后再替换，复制失败时保留原有驱动。
   if ! cp "$driver_source" "$staged_driver" || ! chmod 644 "$staged_driver" ||
      ! mv -f "$staged_driver" "$driver_target/$driver_name"; then
      rm -f "$staged_driver"
      log_content "[错误] 复制数据库驱动失败: ${driver_name}"
      return 1
   fi
   for driver_file in "$driver_target"/$DB_DRIVER_PATTERN; do
      [[ -e "$driver_file" || -L "$driver_file" ]] || continue
      [[ "$driver_file" == "$driver_target/$driver_name" ]] && continue
      if ! rm -f "$driver_file"; then
         log_content "[错误] 清理旧数据库驱动失败: ${driver_file}"
         return 1
      fi
   done
   log_content "已更新数据库驱动: ${driver_name}"
}

# 仅内置 MySQL 要求非空密码；外部数据库沿用用户确认的连接配置。
function validate_database_password() {
   if [[ "${DE_EXTERNAL_DB:-false}" == "false" && -z "${DE_DB_PASSWORD:-}" ]]; then
      log_content "[错误] 使用内置 MySQL 时必须设置 DE_DB_PASSWORD，安装停止。"
      return 1
   fi
}

# 先在同目录创建私有文件，完整生成后再替换，避免密码以默认权限短暂落盘。
function write_private_config() {
   local destination="$1" staged
   shift
   if [[ -L "$destination" || -L "${destination%/*}" || ( -e "$destination" && ! -f "$destination" ) ]]; then
      log_content "[错误] 配置路径不能是符号链接: $destination"
      return 1
   fi
   staged=$(mktemp "${destination%/*}/.de-config.XXXXXX") || return 1
   if ! "$@" > "$staged" || ! chmod 600 "$staged" || ! mv -f -- "$staged" "$destination"; then
      rm -f -- "$staged"
      log_content "[错误] 写入配置失败: $destination"
      return 1
   fi
}

function write_de_environment() {
   env | grep '^DE_'
}

# 仅标准在线升级包允许拉取镜像，不能把缺少 images 的离线包当作在线包。
function is_online_upgrade() {
   [[ "${CURRENT_DIR##*/}" == dataease-online-installer-* && ! -e "$CURRENT_DIR/images" && ! -d "$CURRENT_DIR/docker" ]]
}

function check_and_prepare_env_params() {
   log "当前时间 : $(date)"
   log_title "检查安装环境并初始化环境变量"
   DE_APISIX_PORT=9080

   cd ${CURRENT_DIR}
   if [ -f /usr/bin/dectl ]; then
      # 旧版 dectl version 还会联网查询最新版本，离线升级只读取本机实际版本。
      DE_BASE_OLD=$(grep "^DE_BASE=" /usr/bin/dectl | cut -d'=' -f2-)
      local v3_version=""
      if is_online_upgrade; then
         v3_version=$(dectl version | head -n 2 | grep "v3.")
      elif grep -Fxq 'DE_RUNNING_BASE=${DE_BASE}/dataease3.0' /usr/bin/dectl; then
         v3_version=$(awk '$1 == "image:" && $2 ~ /(^|\/)dataease:v3\./ {print $2; exit}' \
            "$DE_BASE_OLD/dataease3.0/docker-compose.yml")
      fi
      if [[ -z "$DE_BASE_OLD" || -z "$v3_version" ]]; then
         echo "系统当前版本不是 DataEase v3 版本系列，不支持升级到 v3，请检查离线包版本。"
         exit 1;
      fi

      INSTALL_TYPE='upgrade'
   fi

   set -a
   source ${CURRENT_DIR}/install.conf
   if [[ $DE_BASE_OLD ]];then
      DE_BASE=$DE_BASE_OLD
      export DE_BASE=$DE_BASE_OLD
   fi
   if [[ -d $DE_BASE ]] && [[ -f $DE_BASE/dataease3.0/.env ]]; then
      source $DE_BASE/dataease3.0/.env
      INSTALL_TYPE='upgrade'

      conf_install_mode=$(prop $CURRENT_DIR/install.conf DE_INSTALL_MODE)
      if [[ $DE_INSTALL_MODE == 'community' ]] && [[ $conf_install_mode == 'enterprise' ]];then
         DE_INSTALL_MODE=$conf_install_mode
         export DE_INSTALL_MODE=$conf_install_mode
      fi
      log_content "升级安装"
   else
      if [[ -n "$DE_BASE_OLD" ]]; then
         sync_auth_error ENV_MISSING "已安装环境的 .env 缺失" "先恢复原 .env 和原有密钥，再重新升级；旧服务尚未停止"
         exit 1
      fi
      INSTALL_TYPE='install'
      mkdir -p ${DE_BASE}
      log_content "全新安装"
   fi
   set +a

   # 全新安装生成随机 admin 初始密码，写入 .env 后重启/升级复用，避免使用公开默认密码。
   if [[ "$INSTALL_TYPE" == "install" && -z "${DE_ADMIN_PWD:-}" ]]; then
      local generated_pwd
      generated_pwd=$(uuidgen 2>/dev/null | tr -d '-' || cat /proc/sys/kernel/random/uuid 2>/dev/null | tr -d '-')
      if [[ -z "$generated_pwd" ]]; then
         generated_pwd=$(openssl rand -hex 16 2>/dev/null)
      fi
      if [[ -n "$generated_pwd" ]]; then
         DE_ADMIN_PWD="DE-${generated_pwd}"
      else
         DE_ADMIN_PWD="DataEase@123456"
      fi
      export DE_ADMIN_PWD
   fi

   prompt_database_config
   set_database_profile
   validate_database_password || exit 1

   read available_disk <<< $(df -H --output=avail "${DE_BASE}" | tail -1)
   disk_num=${available_disk%[KMGTP]}
   disk_unit=${available_disk##*[0-9.]}
   case $disk_unit in
     K) disk_gb=$(awk -v i="$disk_num" 'BEGIN{printf "%.0f\n", i / 1024 / 1024}') ;;
     M) disk_gb=$(awk -v i="$disk_num" 'BEGIN{printf "%.0f\n", i / 1024}') ;;
     G) disk_gb=${disk_num%.*} ;;
     T) disk_gb=$(awk -v i="$disk_num" 'BEGIN{printf "%.0f\n", 1024 * i}') ;;
     *) disk_gb=${disk_num%.*} ;;
   esac
   [[ $disk_gb -lt 20 ]] && log_content "\033[31m[警告] DataEase 运行目录所在磁盘剩余空间不足 20G 可能无法正常启动!\033[0m"
   }

#
# 鉴权配置和配套镜像准备完成后才停止旧服务
#
function stop_de_service() {
   if [[ -n "$DE_BASE_OLD" ]]; then
      log_content "停止 DataEase 服务"
      if [[ -f /etc/systemd/system/dataease.service ]]; then
         systemctl stop dataease
      else
         dectl stop
      fi
   fi
}

#
# 只在安装阶段生成密钥，升级与重新启动复用已保存的配置
#
function prepare_sync_auth() {
   sync_auth_enabled || return 0
   local installed_auth=false
   [[ "${DE_SYNC_AUTH_VERSION:-}" == "1" ]] && installed_auth=true
   if [[ "$INSTALL_TYPE" == "upgrade" ]]; then
      sync_auth_backup "$DE_RUN_BASE" || return 1
   fi
   sync_auth_prepare "$DE_RUN_BASE" "$installed_auth" || return 1
   DE_SYNC_AUTH_SECRET=$(sed -n 's/^DE_SYNC_AUTH_SECRET=//p' "$DE_RUN_BASE/.env") || return 1
   sync_auth_validate || return 1
   export DE_SYNC_AUTH_SECRET
   export DE_SYNC_AUTH_VERSION=1
}

function set_run_base_path() {
   log_title "设置运行目录"
   DE_RUN_BASE=$DE_BASE/dataease3.0
   CONF_FOLDER=${DE_RUN_BASE}/conf
   TEMPLATES_FOLDER=${DE_RUN_BASE}/templates
   log_content "运行目录 $DE_RUN_BASE"
   log_content "配置文件目录 $CONF_FOLDER"
}

function prepare_de_run_base() {
   validate_database_password || return 1
   log_title "初始化运行目录"
   cd ${CURRENT_DIR}
   mkdir -p ${DE_RUN_BASE}
   log_content "复制安装文件到运行目录"
   cp -r ./dataease/* ${DE_RUN_BASE}/
   mkdir -p "$DE_RUN_BASE/licenses" || return 1
   install -m 0644 "$CURRENT_DIR"/{LICENSE,COPYING,THIRD-PARTY-NOTICES} "$DE_RUN_BASE/licenses/" || return 1

   cd $DE_RUN_BASE
   write_private_config "$DE_RUN_BASE/.env" write_de_environment || return 1

   # 企业版只通过网关访问；容器网络内的 8100 仍供 APISIX 转发使用。
   # 每次安装/升级均从安装包复制模板后处理，避免保留旧的宿主机端口映射。
   if [[ $DE_INSTALL_MODE != "community" ]]; then
      sed -i '/^    ports:$/,+1d' docker-compose.yml
   fi

   mkdir -p ${DE_RUN_BASE}/{cache,logs,conf}
   mkdir -p ${DE_RUN_BASE}/data/{mysql,static-resource,map,etcd_data,geo,appearance,exportData,plugin,font,i18n,report,driver,report-artifacts}
   mkdir -p ${DE_RUN_BASE}/apisix/logs
   mkdir -p ${DE_RUN_BASE}/task/logs
   chmod 777 ${DE_RUN_BASE}/apisix/logs ${DE_RUN_BASE}/data/etcd_data ${DE_RUN_BASE}/task/logs

   if [ "${DE_EXTERNAL_DB}" = "false" ]; then
      sed -i -e "s/^      DE_MYSQL_HOST/      ${DE_DB_HOST}/g" docker-compose.yml
      sed -i -e "s/^. DE_MYSQL_HOST/  ${DE_DB_HOST}/g" docker-compose-mysql.yml
      export DE_DB_PORT=3306
   else
      sed -i -e "/^    depends_on/,+2d" docker-compose.yml
   fi

   log_content "调整配置文件参数"
   cd $DE_RUN_BASE
   if [[ -L "$CONF_FOLDER" ]]; then
      log_content "[错误] 配置目录不能是符号链接: $CONF_FOLDER"
      return 1
   fi
   # 升级时也收紧历史 profile，避免未启用的旧配置仍暴露数据库密码。
   local config_file
   for config_file in "$CONF_FOLDER"/application*.yml "$CONF_FOLDER/mysql.env"; do
      [[ -e "$config_file" || -L "$config_file" ]] || continue
      [[ -f "$config_file" && ! -L "$config_file" ]] || return 1
      chmod 600 "$config_file" || return 1
   done
   # 需要渲染的文件只通过私有写入替换，不能先用模板覆盖旧配置。
   for config_file in "$TEMPLATES_FOLDER"/*; do
      case "${config_file##*/}" in
         application.yml|mysql.env) continue ;;
      esac
      cp -r -- "$config_file" "$CONF_FOLDER" || return 1
   done

   cd ${TEMPLATES_FOLDER}
   templates_files=( application.yml mysql.env )
   for i in "${templates_files[@]}"; do
      if [ -f $i ]; then
         write_private_config "$CONF_FOLDER/$i" envsubst < "$i" || return 1
      fi
   done

   # JPA 模板由数据库类型决定，DE_SPRING_PROFILE 可以包含其他自定义配置。
   if [[ -f "jpa/application-${DE_DB_TYPE}.yml" ]]; then
      write_private_config "$CONF_FOLDER/application-${DE_DB_TYPE}.yml" envsubst < "jpa/application-${DE_DB_TYPE}.yml" || return 1
      log_content "已启用数据库配置 profile: ${DE_DB_TYPE}"
   else
      log_content "[警告] 未找到数据库 jpa 模板 jpa/application-${DE_DB_TYPE}.yml"
   fi

   # 复制数据库驱动到 data/driver
   copy_db_driver || exit 1

   # 内置地图由镜像 map-origin 提供，持久化 map 仅保存用户覆盖文件
}

function update_dectl() {
   log_title "安装 dectl 命令行工具"
   log_content "安装至 /usr/local/bin/dectl & /usr/bin/dectl"
   cd ${CURRENT_DIR}
   sed -i -e "s#DE_BASE=.*#DE_BASE=${DE_BASE}#g" dectl
   \cp dectl /usr/local/bin && chmod +x /usr/local/bin/dectl
   if [ ! -f /usr/bin/dectl ]; then
      ln -s /usr/local/bin/dectl /usr/bin/dectl 2>/dev/null
   fi
}

function prepare_system_settings() {
   log_title "修改操作系统相关设置"
   if which getenforce >/dev/null 2>&1 && [ $(getenforce) == "Enforcing" ];then
      log_content  "关闭 SELINUX"
      setenforce 0
      sed -i "s/SELINUX=enforcing/SELINUX=disabled/g" /etc/selinux/config
   fi

   if which firewall-cmd >/dev/null 2>&1; then
      if systemctl is-active firewalld &>/dev/null ;then
         local access_port=$DE_PORT
         if [[ $DE_INSTALL_MODE != "community" ]]; then
            access_port=$DE_APISIX_PORT
         fi
         log_content "开启防火墙端口 ${access_port}"
         firewall-cmd --zone=public --add-port=${access_port}/tcp --permanent
         firewall-cmd --reload
      else
         log_content "防火墙未开启，忽略端口开放"
      fi
   fi
}

function install_docker() {
   log_title "安装 docker"
   #Install docker
   ##Install Latest Stable Docker Release
   cd ${CURRENT_DIR}

   if which docker >/dev/null 2>&1; then
      log_content "检测到 Docker 已安装，跳过安装步骤"
      log_content "启动 Docker "
      service docker start >/dev/null 2>&1 | tee -a ${CURRENT_DIR}/install.log
   else
      if [[ -d docker ]]; then
         log_content "离线安装 docker"
         cp docker/bin/* /usr/bin/
         cp docker/service/docker.service /etc/systemd/system/
         chmod +x /usr/bin/docker*
         chmod 644 /etc/systemd/system/docker.service
      else
         log_content "在线安装 docker"
         curl -fsSL https://resource.fit2cloud.com/get-docker-linux.sh -o get-docker.sh 2>&1 | tee -a ${CURRENT_DIR}/install.log
         if [[ ! -f get-docker.sh ]];then
            log_content "docker 在线安装脚本下载失败，请稍候重试"
            exit 1
         fi
         sudo sh get-docker.sh 2>&1 | tee -a ${CURRENT_DIR}/install.log
      fi

      docker_config_folder="/etc/docker"
      if [ ! -d "$docker_config_folder" ];then
         mkdir -p "$docker_config_folder"
         cat <<EOF> $docker_config_folder/daemon.json
         {
            "log-driver": "json-file",
            "log-opts": {
               "max-file": "3",
               "max-size": "10m"
            }
         }
EOF
      fi

      log_content "启动 docker"
      systemctl enable docker >/dev/null 2>&1; systemctl daemon-reload; systemctl start docker 2>&1 | tee -a ${CURRENT_DIR}/install.log

      docker version >/dev/null 2>&1
      if [ $? -ne 0 ]; then
         log_content "docker 安装失败"
         exit 1
      else
         log_content "docker 安装成功"

      fi
   fi
}

function install_docker_compose() {
   log_title "安装 docker-compose"
   #Install docker-compose
   cd ${CURRENT_DIR}
   ##Install Latest Stable Docker Compose Release
   docker-compose version >/dev/null 2>&1
   if [ $? -ne 0 ]; then
      docker compose version >/dev/null 2>&1
      if [ $? -eq 0 ]; then
         echo 'docker compose "$@"' > /usr/bin/docker-compose
         chmod +x /usr/bin/docker-compose
      else
         if [[ -d docker ]]; then
            log_content "离线安装 docker-compose"
            cp docker/bin/docker-compose /usr/bin/
            chmod +x /usr/bin/docker-compose
         else
            log_content "在线安装 docker-compose"
            curl -L https://resource.fit2cloud.com/docker/compose/releases/download/v2.29.2/docker-compose-$(uname -s | tr A-Z a-z)-$(uname -m) -o /usr/local/bin/docker-compose 2>&1 | tee -a ${CURRENT_DIR}/install.log
            if [[ ! -f /usr/local/bin/docker-compose ]];then
               log_content "docker-compose 下载失败，请稍候重试"
               exit 1
            fi
            chmod +x /usr/local/bin/docker-compose
            ln -s /usr/local/bin/docker-compose /usr/bin/docker-compose
         fi
      fi

      docker-compose version >/dev/null
      if [ $? -ne 0 ]; then
         log_content "docker-compose 安装失败"
         exit 1
      else
         log_content "docker-compose 安装成功"
      fi
   else
      log_content "检测到 Docker Compose 已安装，跳过安装步骤"
   fi
   export COMPOSE_HTTP_TIMEOUT=180
}

# docker load 会写入归档中的所有标签。仅接受 docker save 生成的单镜像清单。
function check_image_archive() (
   set -o pipefail
   export LC_ALL=C
   # 一次读取 manifest.json 和可选的 OCI index.json，不解包镜像层到磁盘。
   tar -xOf "$1" --wildcards '*[im]*.json' | head -c 8388609 | awk -v image="$2" '
      { json = json $0 "\n" }
      END {
         # 标准镜像名与清单字段无需 JSON 转义。遇到歧义或超限，拒绝导入。
         if (length(json) > 8388608 || index(json, "\\") || index(json, "\0")) exit 1
         count = split(json, token, /"/)
         if (count % 2 == 0) exit 1
         for (i = 1; i <= count; i += 2) gsub(/[[:space:]]/, "", token[i])

         tag = image
         sub(/^.*:/, "", tag)
         for (i = 2; i < count; i += 2) {
            key = tolower(token[i])
            sep = token[i + 1]
            if (substr(sep, 1, 1) != ":") continue
            value = token[i + 2]
            if (key == "repotags") {
               if (sep != ":[" || value != image || token[i + 3] !~ /^\]/) exit 1
               tags++
            }
            if (key == "io.containerd.image.name" && (sep != ":" || value != image)) exit 1
            if (key == "org.opencontainers.image.ref.name" &&
                (sep != ":" || (value != image && value != tag))) exit 1
         }
         if (tags != 1) exit 1
      }'
)

# 同标签的更新在停服前就可能覆盖旧引用。预检失败时恢复，停服后失败则保留备份供恢复。
function finish_upgrade_images() {
   local result="$1" image backup
   for image in "${!upgrade_backups[@]}"; do
      backup=${upgrade_backups[$image]}
      if [[ "$result" != 0 ]]; then
         if [[ "$upgrade_stopped" == true ]] || ! docker image tag "$backup" "$image"; then
            log_content "[警告] 已保留 $image 的原镜像备份 $backup"
            continue
         fi
      fi
      docker image rm "$backup" >/dev/null || log_content "[警告] 未能清理镜像备份 $backup"
   done
}

function prepare_upgrade_images() {
   log_title "升级前准备 DataEase 镜像"
   local file refs image archive platform actual existing backup output
   local -a compose_files=(docker-compose.yml) images=()
   local -A archives=() verified=()
   local offline=false package_files=""
   if ! is_online_upgrade; then
      if [[ ! -d "$CURRENT_DIR/images" ]]; then
         log_content "[错误] 缺少镜像目录 images。请使用完整离线包，在线包请保留原解压目录名。"
         return 1
      fi
      offline=true
   elif [[ -f "$CURRENT_DIR.tar.gz" ]]; then
      # dectl 重试会覆盖解压到同一目录，不能将上次残留的模板当成本次包的文件。
      if ! package_files=$(tar -tzf "$CURRENT_DIR.tar.gz") || [[ -z "$package_files" ]]; then
         log_content "[错误] 无法读取在线升级包清单"
         return 1
      fi
   fi

   # 与 dectl 的组件开关保持一致，但升级包缺少已启用的模板时必须在停服前报错。
   if [[ "${DE_EXTERNAL_DB:-false}" == "false" ]]; then
      compose_files+=(docker-compose-mysql.yml)
   fi
   if [[ "$DE_INSTALL_MODE" != "community" ]]; then
      [[ "$DE_EXTERNAL_APISIX" == "true" ]] || compose_files+=(docker-compose-apisix.yml)
      [[ "$DE_EXTERNAL_SYNC_TASK" == "true" ]] || compose_files+=(docker-compose-task.yml)
      [[ "$DE_EXTERNAL_PLAYWRIGHT" == "true" ]] || compose_files+=(docker-compose-playwright.yml)
   fi
   for file in "${compose_files[@]}"; do
      if [[ -n "$package_files" ]]; then
         local entry="${CURRENT_DIR##*/}/dataease/$file"
         if ! grep -Fxq -e "$entry" -e "./$entry" <<< "$package_files"; then
            log_content "[错误] 在线升级包缺少 $file"
            return 1
         fi
      fi
      # APISIX 模板还包含 etcd，缺任一镜像都不能停服。
      if ! refs=$(awk -v file="$file" '
         $1 == "image:" { if (NF < 2) exit 1; print $2; count++ }
         END { if (count != (file == "docker-compose-apisix.yml" ? 2 : 1)) exit 1 }
      ' "$CURRENT_DIR/dataease/$file") || [[ "$refs" == *DE_TAG* ]]; then
         log_content "[错误] 安装包中的 $file 镜像配置不完整"
         return 1
      fi
      while read -r image; do
         if [[ ! "$image" =~ ^[a-zA-Z0-9][a-zA-Z0-9./:_-]*:[a-zA-Z0-9_.-]+$ ]]; then
            log_content "[错误] $file 中的镜像名或标签无效"
            return 1
         fi
         [[ -z "${archives[$image]+x}" ]] || continue
         archive=""
         if [[ "$offline" == true ]]; then
            archive="$CURRENT_DIR/images/${image##*/}.tar"
            [[ ! -f "$archive.gz" ]] || archive="$archive.gz"
            if [[ ! -s "$archive" || ! -f "$archive" ]]; then
               log_content "[错误] 离线包缺少镜像或文件为空: $image"
               return 1
            fi
         fi
         images+=("$image")
         archives[$image]="$archive"
      done <<< "$refs"
   done

   # systemd 启动 dectl 时不继承终端的 Docker 连接设置。
   if [[ -n "${DOCKER_HOST:-}${DOCKER_CONTEXT:-}${DOCKER_CONFIG:-}" ]]; then
      local daemon service_daemon
      daemon=$(docker info --format '{{.ID}}') || return 1
      service_daemon=$(env -u DOCKER_HOST -u DOCKER_CONTEXT -u DOCKER_CONFIG docker info --format '{{.ID}}') || return 1
      if [[ -z "$daemon" || "$daemon" != "$service_daemon" ]]; then
         log_content "[错误] 当前 Docker 实例与默认服务实例不一致，请检查 Docker 连接设置"
         return 1
      fi
   fi
   platform=$(docker version --format '{{.Server.Os}}/{{.Server.Arch}}') || return 1
   existing=$(docker image ls --format '{{.Repository}}:{{.Tag}}') || return 1
   trap 'finish_upgrade_images "$?"' EXIT
   for image in "${images[@]}"; do
      if grep -Fxq -- "$image" <<< "$existing"; then
         backup="dataease-upgrade-backup:$(date +%s)-$$-${#upgrade_backups[@]}"
         docker image tag "$image" "$backup" || return 1
         upgrade_backups[$image]="$backup"
      fi
   done
   for image in "${images[@]}"; do
      log_content "准备镜像 $image"
      if [[ "$offline" == true ]]; then
         if ! check_image_archive "${archives[$image]}" "$image"; then
            log_content "[错误] 镜像归档损坏或标签与配置不符: $image"
            return 1
         fi
         # 部分 Docker 版本在解包失败时仍返回 0，且旧标签也可能通过 inspect。
         if ! output=$(docker load -i "${archives[$image]}" 2>&1) ||
            ! grep -Fxq "Loaded image: $image" <<< "$output" ||
            grep -Eiq '^(error|failed)([ :]|$)' <<< "$output"; then
            log_content "[错误] 加载镜像 $image 失败或归档标签不符: $output"
            return 1
         fi
      elif ! docker pull "$image"; then
         log_content "[错误] 拉取镜像 $image 失败"
         return 1
      fi
      actual=$(docker image inspect --format '{{.Id}} {{.Os}}/{{.Architecture}}' "$image") || return 1
      if [[ "${actual#* }" != "$platform" ]]; then
         log_content "[错误] 镜像 $image 平台为 ${actual#* }，当前 Docker 需要 $platform"
         return 1
      fi
      verified[$image]=$actual
   done
   for image in "${images[@]}"; do
      actual=$(docker image inspect --format '{{.Id}} {{.Os}}/{{.Architecture}}' "$image") || return 1
      if [[ "$actual" != "${verified[$image]}" ]]; then
         log_content "[错误] 镜像 $image 在升级准备期间发生变化，请检查后重试"
         return 1
      fi
   done
}

function load_de_images() {
   if [[ "$INSTALL_TYPE" == "upgrade" && -d "$CURRENT_DIR/images" ]]; then
      return 0
   fi
   log_title "加载 DataEase 镜像"
   cd "$CURRENT_DIR" || exit 1

   if [[ -d images ]]; then
      local archive image current_images
      current_images=$(docker images --format '{{.Repository}}:{{.Tag}}' | awk -F/ '/dataease/ {print $NF}')
      for archive in images/*.tar.gz images/*.tar; do
         [[ -f "$archive" ]] || continue
         image=${archive##*/}
         image=${image%.gz}
         image=${image%.tar}
         # 使用外部数据库时，跳过内置 MySQL 镜像
         if [[ "${DE_EXTERNAL_DB}" != "false" ]] && [[ "${image,,}" == *mysql* ]]; then
            log_content "使用外部数据库，跳过内置 MySQL 镜像 ${image}"
            continue
         fi
         if grep -Fxq -- "$image" <<< "$current_images"; then
            log_content "已存在镜像 ${image}"
         else
            log_content "加载镜像 ${image}"
            docker load -i "$archive" >> "$CURRENT_DIR/install.log" 2>&1 || {
               log_content "[错误] 加载镜像 ${image} 失败"
               exit 1
            }
         fi
      done
   else
      DEVERSION=$(cat ${CURRENT_DIR}/dataease/templates/version)
      curl -sfL https://resource.fit2cloud.com/installation-log.sh | sh -s de ${INSTALL_TYPE} ${DEVERSION}
   fi
}

function set_de_service() {
   log_title "配置 DataEase 服务"

   # 判断是否为wsl
   local is_wsl= false
   if grep -qE "(Microsoft|microsoft|WLS)" /proc/version; then
      is_wsl=true
   fi

   if [[ -f /etc/init.d/dataease ]];then
      if which chkconfig >/dev/null 2>&1;then
         chkconfig dataease >/dev/null
         if [ $? -eq 0 ]; then
            chkconfig --del dataease
         fi
      fi
      rm -f /etc/init.d/dataease
   fi

   if [[ ! -f /etc/systemd/system/dataease.service ]];then
      log_content "配置 dataease Service"
      cp ${DE_RUN_BASE}/bin/dataease/dataease.service /etc/systemd/system/
      #--- 如果是 WSL，则移除 service 文件中对 docker 的依赖 ---
      if [ "$is_wsl" = true ]; then
         log_content "检测到 WSL 环境，移除 dataease.service 中的 Docker 依赖配置"
         sed -i '/docker.service/d' /etc/systemd/system/dataease.service
      fi
      #------------------------------------------------------
      chmod 644 /etc/systemd/system/dataease.service
      log_content "配置开机自启动"
      systemctl enable dataease >/dev/null 2>&1; systemctl daemon-reload | tee -a ${CURRENT_DIR}/install.log
   fi
}

function start_de_service() {
   log_title "启动 DataEase 服务"
   if ! (set -o pipefail; systemctl start dataease 2>&1 | tee -a ${CURRENT_DIR}/install.log); then
      log_content "[错误] DataEase 启动失败，安装或升级未完成，请检查服务和容器日志"
      return 1
   fi

   access_port=$DE_PORT
   if [[ $DE_INSTALL_MODE != "community" ]];then
      access_port=$DE_APISIX_PORT
   fi

   echo
   if [[ $INSTALL_TYPE != "upgrade" ]];then
      echo -e "======================= 安装完成 =======================\n" 2>&1 | tee -a ${CURRENT_DIR}/install.log
      echo -e "系统登录信息如下:\n\t访问地址: http://服务器IP:$access_port\n\t用户名: admin\n\t初始密码: ${DE_ADMIN_PWD:-DataEase@123456}" 2>&1 | tee -a ${CURRENT_DIR}/install.log
   else
      echo -e "======================= 升级完成 =======================\n" 2>&1 | tee -a ${CURRENT_DIR}/install.log
   fi
}

function main() {
   local notice
   for notice in LICENSE COPYING THIRD-PARTY-NOTICES; do
      if [[ ! -s "$CURRENT_DIR/$notice" ]]; then
         echo "安装包缺少 $notice，请使用完整安装包" >&2
         exit 1
      fi
   done
   source "$CURRENT_DIR/dataease/bin/sync-auth.sh" || {
      echo "同步鉴权准备组件缺失，请使用完整安装包，安装或升级已停止" >&2
      exit 1
   }
   check_and_prepare_env_params
   set_run_base_path
   if [[ "$DE_DB_TYPE" == "gaussdb" ]]; then
      if [[ "$DE_EXTERNAL_DB" != "true" || -z "${DE_DB_SCHEMA:-}" ]]; then
         log_content "[错误] GaussDB 需使用外部数据库并指定已创建的 DE_DB_SCHEMA"
         exit 1
      fi
      copy_db_driver --check || exit 1
   fi
   if [[ "$INSTALL_TYPE" == "upgrade" ]]; then
      declare -gA upgrade_backups=()
      upgrade_stopped=false
      prepare_upgrade_images || exit 1
   fi
   prepare_sync_auth || exit 1
   stop_de_service || {
      log_content "[错误] 停止旧服务失败，安装或升级已中止"
      exit 1
   }
   if [[ "$INSTALL_TYPE" == "upgrade" ]]; then
      upgrade_stopped=true
   fi
   prepare_de_run_base || exit 1
   update_dectl
   prepare_system_settings
   install_docker
   install_docker_compose
   # 首装也先加载包内配套镜像，再由通用加载逻辑跳过同名同版本镜像。
   if [[ "$INSTALL_TYPE" != "upgrade" ]]; then
      sync_auth_prepare_images "$CURRENT_DIR" || exit 1
   fi
   load_de_images
   set_de_service
   start_de_service || exit 1
}

main
