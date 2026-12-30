#!/bin/bash

echo "如需备份 DataEase 数据，请执行 dectl backup 进行备份。如您的 dectl 命令不支持 backup 命令，请升级版本。"
read -r -p "即将卸载 DataEase 服务，包括删除运行目录、数据及相关镜像，是否继续? [Y/n] " input

case $input in
   [yY][eE][sS]|[yY])
      echo "Yes"
      ;;
   [nN][oO]|[nN])
      echo "No"
      exit 1
      ;;
   *)
      echo "无效输入..."
      exit 1
      ;;
esac

abort_uninstall() {
   echo "$1，已中止卸载，未清理${2:-镜像和运行目录}。" >&2
   exit 1
}

# 从已安装的 V2 命令读取路径，不执行脚本，也不在配置缺失时猜测默认目录。
dectl_path=/usr/bin/dectl
[[ -f "$dectl_path" ]] || dectl_path=/usr/local/bin/dectl
if [[ ! -f "$dectl_path" ]] || [[ $(grep '^DE_RUNNING_BASE=' "$dectl_path") != "DE_RUNNING_BASE=\${DE_BASE}/dataease2.0" ]]; then
   abort_uninstall "未找到 DataEase V2 的 dectl，请确认安装版本和目录"
fi
base_assignment=$(grep '^DE_BASE=' "$dectl_path") || abort_uninstall "未找到 dectl 中的 DE_BASE 配置"
[[ "$base_assignment" != *$'\n'* ]] || abort_uninstall "dectl 中的 DE_BASE 配置不唯一"
DE_BASE=${base_assignment#DE_BASE=}
if [[ "$DE_BASE" == \"*\" || "$DE_BASE" == \'*\' ]]; then
   DE_BASE=${DE_BASE:1:${#DE_BASE}-2}
fi
while [[ "$DE_BASE" == *//* ]]; do DE_BASE=${DE_BASE//\/\//\/}; done
DE_BASE=${DE_BASE%/}
if [[ "$DE_BASE" != /* || "$DE_BASE" == *[[:space:]\\]* || ! -d "$DE_BASE" ||
      "$(cd -P -- "$DE_BASE" && pwd -P)" != "$DE_BASE" ]]; then
   abort_uninstall "DE_BASE 不是有效的绝对安装目录"
fi
runtime_path="$DE_BASE/dataease2.0"
if [[ -L "$runtime_path" || ! -d "$runtime_path" ||
      ! -f "$runtime_path/.env" || -L "$runtime_path/.env" ||
      ! -f "$runtime_path/docker-compose.yml" || -L "$runtime_path/docker-compose.yml" ]]; then
   abort_uninstall "安装目录包含符号链接或缺少实例标记，请核实后手工处理"
fi

# dectl 在 dataease2.0 下执行 down -v。Compose 按项目名而非工作目录选取容器。
project=dataease20
settings=$(awk '/^[[:space:]]*(export[[:space:]]+)?(COMPOSE_PROJECT_NAME|DE_BASE|DE_RUNNING_BASE|DOCKER_HOST|DOCKER_CONTEXT|DOCKER_CONFIG)[[:space:]]*=/ {
   sub(/^[[:space:]]*(export[[:space:]]+)?/, ""); print
}' "$runtime_path/.env") || abort_uninstall "无法读取 Compose 项目配置"
while IFS='=' read -r key value; do
   if [[ "$value" == \"*\" || "$value" == \'*\' ]]; then
      value=${value:1:${#value}-2}
   fi
   case "$key" in
      '') continue ;;
      DE_BASE) [[ "$value" -ef "$DE_BASE" ]] || abort_uninstall ".env 与 dectl 的安装目录不一致" ;;
      COMPOSE_PROJECT_NAME)
         [[ "$value" =~ ^[a-z0-9][a-z0-9_-]*$ ]] || abort_uninstall "无法确认 .env 中的 Compose 项目名"
         project=$value
         ;;
      *) abort_uninstall ".env 覆盖了运行目录或 Docker 连接配置，请先核实" ;;
   esac
done <<< "$settings"
if [[ -n "${COMPOSE_PROJECT_NAME:-}" && "$COMPOSE_PROJECT_NAME" != "$project" ]]; then
   abort_uninstall "当前 COMPOSE_PROJECT_NAME 与安装配置不一致，请核实后重试"
fi
# V2 发布模板均不指定顶层 name。自定义项目不能套用目录推导的默认值。
for file in "$runtime_path"/docker-compose{,-mysql,-apisix,-task,-playwright}.yml; do
   [[ -f "$file" ]] || continue
   custom_name=$(awk '/^["\047]?name["\047]?[[:space:]]*:/ {print FILENAME; exit}' "$file") ||
      abort_uninstall "无法检查 Compose 配置"
   [[ -z "$custom_name" ]] || abort_uninstall "$file 自定义了 Compose 项目名，请先核实项目归属"
done

runtime_id=$(stat -c '%d:%i' -- "$runtime_path") || abort_uninstall "无法确认安装目录"
check_mounts() {
   local mounts
   [[ $(stat -c '%d:%i' -- "$runtime_path") == "$runtime_id" ]] ||
      abort_uninstall "安装目录已变更" "$1"
   # 同一文件系统上的 bind mount 也不能交给 rm -rf 处理。
   mounts=$(awk -v root="$runtime_path/" 'index($5 "/", root) == 1 {print $5}' /proc/self/mountinfo) ||
      abort_uninstall "无法检查安装目录挂载点" "$1"
   [[ -z "$mounts" ]] || abort_uninstall "安装目录或子目录为挂载点，请先核实并卸载挂载点：$mounts" "$1"
}

declare -A instance_images=() used_images=()
check_containers() {
   local phase=$1 pending=$2 ids records record name image_id ref label workdir source dest own=false
   local -a containers
   ids=$(docker ps -aq --no-trunc) || abort_uninstall "无法查询 Docker 容器" "$pending"
   [[ -n "$ids" ]] || return 0
   mapfile -t containers <<< "$ids"
   # 一次读取运行及已退出的容器。每条容器记录后紧跟它的宿主机挂载路径。
   records=$(docker container inspect --format \
      '{{.Name}}|{{.Image}}|{{.Config.Image}}|{{index .Config.Labels "com.docker.compose.project"}}|{{index .Config.Labels "com.docker.compose.project.working_dir"}}{{range .Mounts}}{{if .Source}}{{printf "\nM|%s|%s" .Destination .Source}}{{end}}{{end}}' \
      "${containers[@]}") || abort_uninstall "无法检查 Docker 容器归属和挂载" "$pending"
   while IFS= read -r record; do
      if [[ "$record" == M\|* ]]; then
         IFS='|' read -r _ dest source <<< "$record"
         source=$(readlink -m -- "$source") || abort_uninstall "无法确认容器挂载路径" "$pending"
         if [[ "$own" == true ]]; then
            if [[ "$source/" != "$runtime_path/"* && ( "$dest" == /var/lib/mysql || "$dest" == /opt/apps/config || "$source/" == */dataease2.0/* ) ]]; then
               abort_uninstall "容器 $name 的数据挂载与安装目录不一致：$source" "$pending"
            fi
         elif [[ "$source/" == "$runtime_path/"* || "$runtime_path/" == "${source%/}/"* ]]; then
            abort_uninstall "容器 $name 挂载了安装目录或相关路径：$source，请先解除占用" "$pending"
         fi
         continue
      fi
      IFS='|' read -r name image_id ref label workdir <<< "$record"
      [[ "$name" == /* && -n "$image_id" && -n "$ref" ]] || abort_uninstall "无法解析容器信息" "$pending"
      own=false
      if [[ "$label" == "$project" || "$workdir" == "$runtime_path" ]]; then
         [[ "$label" == "$project" && "$workdir" == "$runtime_path" ]] ||
            abort_uninstall "容器 $name 的 Compose 项目名与安装目录不匹配，请先核实项目归属" "$pending"
         [[ "$phase" == before ]] ||
            abort_uninstall "仍有 DataEase 容器未移除，请先执行 $dectl_path stop 再重试" "$pending"
         own=true
         if [[ "$ref" == registry.cn-qingdao.aliyuncs.com/dataease/*:* && "$ref" != *@* ]]; then
            instance_images["$ref"]=$image_id
         fi
      elif [[ "$phase" == after ]]; then
         used_images["$image_id"]=1
         used_images["$ref"]=1
      fi
   done <<< "$records"
}

# 本机服务使用本地 Docker，不能用其他主机的空查询结果判定已停服。
local_docker_host=unix:///var/run/docker.sock
if [[ -n "${DOCKER_HOST:-}" || -n "${DOCKER_CONTEXT:-}" || -s "${DOCKER_CONFIG:-$HOME/.docker}/config.json" ]]; then
   docker_host=$(docker context inspect --format '{{.Endpoints.docker.Host}}') ||
      abort_uninstall "无法确认 Docker 连接目标"
   [[ "$docker_host" == "$local_docker_host" || ( "$docker_host" == unix://* && "${docker_host#unix://}" -ef /var/run/docker.sock ) ]] ||
      abort_uninstall "当前 Docker 连接目标与本机默认服务不一致，请核实后重试"
fi
unset DOCKER_CONTEXT
export DOCKER_HOST="$local_docker_host"

check_containers before "镜像和运行目录"
check_mounts "镜像和运行目录"
echo "停止 DataEase 服务"
service_type=none
if [[ -f /etc/systemd/system/dataease.service ]]; then
   service_type=systemd
   command -v systemctl >/dev/null 2>&1 || abort_uninstall "未找到 systemctl，无法停止 DataEase 服务"
   # ExecStop 由 systemd 启动，不继承本脚本所校验的终端环境。
   overrides=$(
      set -o pipefail
      { systemctl show dataease -p Environment -p EnvironmentFiles && systemctl show-environment; } |
         awk '/^EnvironmentFiles=.|(COMPOSE_PROJECT_NAME|DOCKER_HOST|DOCKER_CONTEXT|DOCKER_CONFIG)=/ {print "override"}'
   ) || abort_uninstall "无法检查 DataEase 服务环境"
   [[ -z "$overrides" ]] || abort_uninstall "服务环境可能覆盖 Compose 项目或 Docker 连接，请先核实"
   systemctl stop dataease || abort_uninstall "停止 DataEase 服务失败"
elif [[ -f /etc/init.d/dataease ]]; then
   service_type=sysv
   service dataease stop >/dev/null || abort_uninstall "停止 DataEase 服务失败"
else
   # 卸载中断后重试时，服务文件可能已移除。
   echo "未找到 DataEase 服务文件，跳过服务移除，检查本实例的容器状态。" >&2
fi

# systemd 启动失败时，stop 可能成功返回却未调用 dectl stop。
check_containers after "镜像和运行目录"
check_mounts "镜像和运行目录"

if [[ "$service_type" == systemd ]]; then
   echo "移除 DataEase 服务"
   systemctl disable dataease || abort_uninstall "取消 DataEase 开机自启失败"
   rm -f /etc/systemd/system/dataease.service || abort_uninstall "删除 DataEase 服务文件失败"
   systemctl daemon-reload || abort_uninstall "服务文件已删除，请在 systemctl daemon-reload 成功后重试"
elif [[ "$service_type" == sysv ]]; then
   echo "移除 DataEase 服务"
   if command -v chkconfig >/dev/null 2>&1; then
      chkconfig --del dataease || abort_uninstall "移除 DataEase 自启动项失败"
   elif command -v update-rc.d >/dev/null 2>&1; then
      update-rc.d -f dataease remove || abort_uninstall "移除 DataEase 自启动项失败"
   else
      echo "未找到 chkconfig 或 update-rc.d，已跳过自启动项清理，请手动检查残留的启动链接。" >&2
   fi
   rm -f /etc/init.d/dataease || abort_uninstall "删除 DataEase 启动脚本失败"
fi

cleanup_images() {
   local ref id containers current_id
   if (( ${#instance_images[@]} == 0 )); then
      echo "未找到可确认归属的 DataEase 镜像，跳过镜像清理。"
      return 0
   fi
   for ref in "${!instance_images[@]}"; do
      id=${instance_images[$ref]}
      containers=$(docker ps -aq --filter "ancestor=$id") || return 1
      if [[ -n "$containers" || -n "${used_images[$id]:-}" || -n "${used_images[$ref]:-}" ]]; then
         echo "保留共享或标签已变更的镜像 $ref"
         continue
      fi
      # 每次删除前重新核对标签，避免误删卸载期间拉取的同名新镜像。
      current_id=$(docker image ls --no-trunc --format '{{.ID}}' "$ref") || return 1
      if [[ "$current_id" != "$id" ]]; then
         echo "跳过已移除或标签已变更的镜像 $ref"
         continue
      fi
      docker image rm --no-prune -- "$ref" || return 1
   done
}

cleanup_images || abort_uninstall "镜像清理失败" "运行目录"

# 清理镜像期间容器可能重新启动，删除数据前再次确认。
check_containers final "运行目录"
check_mounts "运行目录"
rm -rf --one-file-system -- "$runtime_path" || exit 1
if [[ -L /usr/bin/dectl && /usr/bin/dectl -ef /usr/local/bin/dectl ]]; then
   rm -f /usr/local/bin/dectl || exit 1
fi
rm -f -- "$dectl_path" || exit 1

echo "DataEase 服务卸载完成"
