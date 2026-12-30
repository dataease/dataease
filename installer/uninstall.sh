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
if [[ ! -f "$dectl_path" ]] || ! grep -Fxq 'DE_RUNNING_BASE=${DE_BASE}/dataease2.0' "$dectl_path"; then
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
if [[ "$DE_BASE" != /* || "$DE_BASE" == *$'\r'* || ! -d "$DE_BASE" ||
      "$(cd -P -- "$DE_BASE" && pwd -P)" != "$DE_BASE" ]]; then
   abort_uninstall "DE_BASE 不是有效的绝对安装目录"
fi
runtime_path="$DE_BASE/dataease2.0"
if [[ -L "$runtime_path" || ! -d "$runtime_path" ||
      ! -f "$runtime_path/.env" || -L "$runtime_path/.env" ||
      ! -f "$runtime_path/docker-compose.yml" || -L "$runtime_path/docker-compose.yml" ]]; then
   abort_uninstall "安装目录包含符号链接或缺少实例标记，请核实后手工处理"
fi

check_containers_removed() {
   local containers
   # 已退出的容器也会占用镜像。只检查当前安装目录对应的 Compose 实例。
   containers=$(docker ps -aq --filter "label=com.docker.compose.project.working_dir=$runtime_path") ||
      abort_uninstall "无法确认 DataEase 容器状态" "$1"
   [[ -z "$containers" ]] || abort_uninstall "仍有 DataEase 容器未移除，请先执行 $dectl_path stop 再重试" "$1"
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

echo "停止 DataEase 服务"
service_type=none
if [[ -f /etc/systemd/system/dataease.service ]]; then
   service_type=systemd
   command -v systemctl >/dev/null 2>&1 || abort_uninstall "未找到 systemctl，无法停止 DataEase 服务"
   systemctl stop dataease || abort_uninstall "停止 DataEase 服务失败"
elif [[ -f /etc/init.d/dataease ]]; then
   service_type=sysv
   service dataease stop >/dev/null || abort_uninstall "停止 DataEase 服务失败"
else
   # 卸载中断后重试时，服务文件可能已移除。
   echo "未找到 DataEase 服务文件，跳过服务移除，检查本实例的容器状态。" >&2
fi

# systemd 启动失败时，stop 可能成功返回却未调用 dectl stop。
check_containers_removed "镜像和运行目录"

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
   local image_group=$1
   local repository_prefix=$2
   local image_list image_ref
   local -a image_refs=()
   shift 2

   if ! image_list=$(docker image ls "$@"); then
      echo "获取 ${image_group}列表失败，请检查 Docker 错误。" >&2
      return 1
   fi

   while IFS= read -r image_ref; do
      if [[ -n "$image_ref" && "$image_ref" == "$repository_prefix"* && "$image_ref" != *':<none>' ]]; then
         image_refs+=("$image_ref")
      fi
   done <<< "$image_list"
   if (( ${#image_refs[@]} == 0 )); then
      return 0
   fi

   echo "清理 ${image_group}"
   if ! docker rmi -- "${image_refs[@]}"; then
      echo "清理 ${image_group}失败，请检查 Docker 错误。" >&2
      return 1
   fi
}

image_cleanup_failed=0
cleanup_images "虚悬镜像" "" --quiet --filter dangling=true || image_cleanup_failed=1
cleanup_images "DataEase 镜像" "registry.cn-qingdao.aliyuncs.com/dataease/" \
   --format '{{.Repository}}:{{.Tag}}' || image_cleanup_failed=1

if (( image_cleanup_failed )); then
   abort_uninstall "镜像清理失败" "运行目录"
fi

# 清理镜像期间容器可能重新启动，删除数据前再次确认。
check_containers_removed "运行目录"
rm -rf -- "$runtime_path" || exit 1
if [[ -L /usr/bin/dectl && /usr/bin/dectl -ef /usr/local/bin/dectl ]]; then
   rm -f /usr/local/bin/dectl || exit 1
fi
rm -f -- "$dectl_path" || exit 1

echo "DataEase 服务卸载完成"
