#!/bin/bash
set -eo pipefail

echo "如需备份 DataEase 数据，请执行 dectl backup 进行备份。如您的 dectl 命令不支持 backup 命令，请升级版本。"
read -r -p "即将卸载 DataEase 服务，包括删除运行目录、数据及相关镜像，是否继续? [Y/n] " input
case "$input" in
   [yY][eE][sS]|[yY]) echo "Yes" ;;
   [nN][oO]|[nN]) echo "No"; exit 1 ;;
   *) echo "无效输入..."; exit 1 ;;
esac

abort_uninstall() {
   echo "$1，已中止卸载。" >&2
   exit 1
}

# 只读安装器写入的字面量，不执行 dectl 或 .env。
read_setting() {
   local value
   value=$(sed -nE "s/^[[:space:]]*(export[[:space:]]+)?$1=//p" "$2") || return 1
   if [[ "$value" == \"*\" || "$value" == \'*\' ]]; then
      value=${value:1:${#value}-2}
   fi
   printf '%s\n' "$value"
}

dectl_path=/usr/bin/dectl
[[ -f "$dectl_path" ]] || dectl_path=/usr/local/bin/dectl
[[ $(read_setting DE_RUNNING_BASE "$dectl_path") == "\${DE_BASE}/dataease2.0" ]] || abort_uninstall "未找到 DataEase V2 的 dectl"
base=$(read_setting DE_BASE "$dectl_path")
while [[ "$base" == *//* ]]; do base=${base//\/\//\/}; done
base=${base%/}
runtime_path="$base/dataease2.0"
if [[ "$base" != /* || "$base" == *[[:space:]\\]* || "$(readlink -e -- "$runtime_path")" != "$runtime_path" ||
      ! -f "$runtime_path/.env" || -L "$runtime_path/.env" ||
      ! -f "$runtime_path/docker-compose.yml" || -L "$runtime_path/docker-compose.yml" ]]; then
   abort_uninstall "安装目录无效、包含符号链接或缺少实例标记"
fi
runtime_id=$(stat -c '%d:%i' "$runtime_path")

# 与本机服务使用同一 Docker，避免把远端的空查询结果当作已停机。
if [[ -n "$DOCKER_HOST$DOCKER_CONTEXT" || -s "${DOCKER_CONFIG:-$HOME/.docker}/config.json" ]]; then
   host=$(docker context inspect --format '{{.Endpoints.docker.Host}}')
   [[ "$host" == unix://* && "${host#unix://}" -ef /var/run/docker.sock ]] || abort_uninstall "当前 Docker 连接不是本机服务"
fi
unset DOCKER_CONTEXT
export DOCKER_HOST=unix:///var/run/docker.sock

# V2 的 dectl 在 dataease2.0 下执行 down -v，默认项目名为 dataease20。
awk '/^[[:space:]]*(export[[:space:]]+)?(DE_RUNNING_BASE|DOCKER_HOST|DOCKER_CONTEXT)=/ {exit 1}' "$runtime_path/.env" ||
   abort_uninstall "请核实 .env 中的运行目录或 Docker 连接配置"
env_base=$(read_setting DE_BASE "$runtime_path/.env")
[[ -z "$env_base" || "$env_base" -ef "$base" ]] || abort_uninstall ".env 与 dectl 的安装目录不一致"
project=$(read_setting COMPOSE_PROJECT_NAME "$runtime_path/.env")
project=${project:-dataease20}
[[ "$project" =~ ^[a-z0-9][a-z0-9_-]*$ && "${COMPOSE_PROJECT_NAME:-$project}" == "$project" ]] ||
   abort_uninstall "请核实 COMPOSE_PROJECT_NAME"
awk '/^["\047]?name["\047]?[[:space:]]*:/ {exit 1}' "$runtime_path"/docker-compose*.yml ||
   abort_uninstall "自定义了 Compose 项目名或配置无法读取，请先核实项目归属"

declare -A images=()
check_containers() {
   local ids records id ref name dir mounts src
   local -a containers sources
   ids=$(docker ps -aq --no-trunc) || abort_uninstall "无法查询 Docker 容器"
   [[ -n "$ids" ]] || return 0
   mapfile -t containers <<< "$ids"
   records=$(docker container inspect --format \
      '{{.Image}}|{{.Config.Image}}|{{index .Config.Labels "com.docker.compose.project"}}|{{index .Config.Labels "com.docker.compose.project.working_dir"}}{{range .Mounts}}|{{.Source}}{{end}}' \
      "${containers[@]}") || abort_uninstall "无法检查容器归属"
   while IFS='|' read -r id ref name dir mounts; do
      [[ -n "$id" && -n "$ref" ]] || abort_uninstall "无法解析容器信息"
      if [[ "$name" == "$project" || "$dir" == "$runtime_path" ]]; then
         [[ "$name" == "$project" && "$dir" == "$runtime_path" ]] || abort_uninstall "Compose 项目名与安装目录不匹配"
         [[ "$1" == before ]] || abort_uninstall "仍有 DataEase 容器未移除，请先执行 $dectl_path stop 再重试"
         if [[ "$ref" == registry.cn-qingdao.aliyuncs.com/dataease/*:* && "$ref" != *@* ]]; then
            images["$ref"]=$id
         fi
      elif [[ "$1" == after ]]; then
         # 同标签升级后，其他容器可能仍使用旧镜像 ID。
         unset "images[$ref]"
      fi

      # 无 Compose 标签的容器也可能直接挂载本实例的数据。
      IFS='|' read -ra sources <<< "$mounts"
      for src in "${sources[@]}"; do
         [[ -n "$src" ]] || continue
         src=$(readlink -m -- "$src")
         if [[ "$dir" == "$runtime_path" ]]; then
            [[ "$src/" != */dataease2.0/* || "$src/" == "$runtime_path/"* ]] || abort_uninstall "容器数据挂载与安装目录不一致"
         elif [[ "$src/" == "$runtime_path/"* || "$runtime_path/" == "${src%/}/"* ]]; then
            abort_uninstall "其他容器挂载了安装目录或相关路径：$src"
         fi
      done
   done <<< "$records"
}

check_instance() {
   check_containers "$1"
   # 同一文件系统内的 bind mount 不能仅靠 rm --one-file-system 排除。
   [[ $(stat -c '%d:%i' "$runtime_path") == "$runtime_id" ]] || abort_uninstall "安装目录已变更"
   awk -v root="$runtime_path/" 'index($5 "/", root) == 1 {exit 1}' /proc/self/mountinfo ||
      abort_uninstall "无法确认安装目录及其子目录无挂载点"
}

check_instance before
echo "停止 DataEase 服务"
if [[ -f /etc/systemd/system/dataease.service ]]; then
   # 仅拒绝可能让 ExecStop 指向另一实例的显式覆盖。
   env_files=()
   files=$(systemctl show dataease -p EnvironmentFiles)
   while read -r entry _; do
      [[ "$entry" == EnvironmentFiles=/* ]] || continue
      env_files+=("${entry#*=}")
   done <<< "$files"
   { systemctl show dataease -p Environment && systemctl show-environment; } |
      awk '/(^|[[:space:]="])(COMPOSE_PROJECT_NAME|DOCKER_HOST|DOCKER_CONTEXT)=/ {exit 1}' - "${env_files[@]}" ||
      abort_uninstall "请核实服务环境中的 Compose 或 Docker 配置"
   systemctl stop dataease || abort_uninstall "停止 DataEase 服务失败"
elif [[ -f /etc/init.d/dataease ]]; then
   service dataease stop || abort_uninstall "停止 DataEase 服务失败"
fi

# systemd 启动失败时，stop 成功也可能没有执行 ExecStop。已退出的容器同样占用镜像。
check_instance after
if [[ -f /etc/systemd/system/dataease.service ]]; then
   systemctl disable dataease
   rm -f /etc/systemd/system/dataease.service
   systemctl daemon-reload
elif [[ -f /etc/init.d/dataease ]]; then
   if command -v chkconfig >/dev/null; then
      chkconfig --del dataease
   elif command -v update-rc.d >/dev/null; then
      update-rc.d -f dataease remove
   fi
   rm -f /etc/init.d/dataease
fi

# 只清理停服前属于本实例的标签，跳过共享镜像和已指向其他版本的标签。
if (( ${#images[@]} == 0 )); then
   echo "无可确认归属的镜像，跳过镜像清理。"
fi
for ref in "${!images[@]}"; do
   id=${images[$ref]}
   current=$(docker image ls --no-trunc --format '{{.ID}}' "$ref") || abort_uninstall "获取镜像信息失败"
   [[ "$current" == "$id" ]] || continue
   users=$(docker ps -aq --filter "ancestor=$id") || abort_uninstall "无法确认镜像占用情况"
   [[ -z "$users" ]] || continue
   docker image rm --no-prune -- "$ref" || abort_uninstall "镜像清理失败，已保留运行目录"
done

check_instance after
rm -rf --one-file-system -- "$runtime_path"
if [[ -L /usr/bin/dectl && /usr/bin/dectl -ef /usr/local/bin/dectl ]]; then
   rm -f /usr/local/bin/dectl
fi
rm -f -- "$dectl_path"

echo "DataEase 服务卸载完成"
