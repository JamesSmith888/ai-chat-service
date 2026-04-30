#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# ai-chat-service 一键部署脚本（Alibaba Cloud Linux 3 / RHEL 系兼容）
#
# 适用场景：2 vCPU / 1.9 GB RAM 的小型公网测试机或同等规模生产机。
# 满足 AGENTS.md 核心约束 #12：java -jar + JAVA_TOOL_OPTIONS + systemd
# Restart=always + cgroup MemoryMax 三件套。
#
# 用法（首次部署，root 直接执行；本环境仓库位于 /root/ai-chat-service）：
#   1. 把仓库 clone 到 /root/ai-chat-service（或通过环境变量覆盖 APP_DIR）
#   2. cp /root/ai-chat-service/deploy/ai-chat-service.env.example \
#         /etc/ai-chat-service.env
#      并填入真实 DB / JWT / API key（chmod 600 自动设置）
#   3. bash /root/ai-chat-service/deploy/deploy.sh
#
# 后续升级：
#   cd /root/ai-chat-service && git pull
#   bash deploy/deploy.sh --no-user --no-unit   # 仅重新打包+重启
#
# 注意：仓库放在 /root 下时，appuser 默认无法进入 /root（700）。脚本会自动
# 给 /root 加 o+x（仅"可进入"，不可 ls），并把 APP_DIR 属主改为 APP_USER。
# 若不接受这一改动，请把仓库迁到 /opt 并通过 APP_DIR 环境变量覆盖。
#
# 退出码：非 0 即失败；脚本采用 set -euo pipefail，任何错误立刻中止。
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail

# ── 可调参数（脚本顶部集中维护） ───────────────────────────────────────────
APP_NAME="ai-chat-service"
APP_DIR="${APP_DIR:-/root/ai-chat-service}"
APP_USER="${APP_USER:-appuser}"
LOG_DIR="${LOG_DIR:-/var/log/${APP_NAME}}"
ENV_FILE="${ENV_FILE:-/etc/${APP_NAME}.env}"
UNIT_FILE="/etc/systemd/system/${APP_NAME}.service"
JAR_GLOB="${APP_DIR}/target/${APP_NAME}-*.jar"

# 容量上限（Alibaba Cloud Linux 3 / 2C1.9G 实测合理值）
JVM_XMX="512m"
JVM_XMS="256m"
JVM_METASPACE_MAX="192m"
CGROUP_MEMORY_HIGH="800M"      # 软告警，到达后内核优先回收本进程
CGROUP_MEMORY_MAX="950M"        # 硬上限；仍 < 物理 1.9GB 一半，OS 不会卡死

# 命令行选项
SKIP_USER=false
SKIP_UNIT=false
SKIP_PACKAGE=false
for arg in "$@"; do
  case "$arg" in
    --no-user)    SKIP_USER=true ;;
    --no-unit)    SKIP_UNIT=true ;;
    --no-package) SKIP_PACKAGE=true ;;
    -h|--help)
      grep -E '^# ' "$0" | sed 's/^# \{0,1\}//'
      exit 0 ;;
    *) echo "[deploy] unknown arg: $arg"; exit 2 ;;
  esac
done

log() { echo -e "\033[1;32m[deploy]\033[0m $*"; }
warn() { echo -e "\033[1;33m[deploy]\033[0m $*" >&2; }
die() { echo -e "\033[1;31m[deploy]\033[0m $*" >&2; exit 1; }

# ── 0. 前置检查 ───────────────────────────────────────────────────────────
[[ $EUID -eq 0 ]] || die "请用 root 或 sudo 运行（需创建用户、写 systemd unit）"
[[ -d "$APP_DIR" ]] || die "APP_DIR=$APP_DIR 不存在；先 git clone 到该路径"
[[ -x "$APP_DIR/mvnw" ]] || die "$APP_DIR/mvnw 不可执行"
command -v java >/dev/null 2>&1 || die "未安装 java；请先 'dnf install -y java-21-openjdk-headless'"
command -v systemctl >/dev/null 2>&1 || die "无 systemd；本脚本依赖 systemd"

# ── 1. 创建系统用户（无登录 shell，无 home，专跑应用） ─────────────────────
if ! $SKIP_USER && ! id -u "$APP_USER" >/dev/null 2>&1; then
  log "创建系统用户 $APP_USER"
  useradd --system --no-create-home --shell /sbin/nologin "$APP_USER"
else
  log "用户 $APP_USER 已存在，跳过"
fi

# ── 1.5 确保 APP_USER 拥有可写的 HOME ─────────────────────────────────────
# useradd --no-create-home 时 /etc/passwd HOME 字段（如 /home/appuser）不存在，
# 任何使用 'sudo -H' 或忽略外部 HOME env 的工具（mvnw / gradle wrapper / npm /
# pip 等）都会 mkdir ~/.cache 失败。这里幂等创建该目录并 chown，作为 env
# HOME=APP_DIR 之外的兜底防线（无副作用：目录存在则直接 noop）。
APP_USER_HOME=$(getent passwd "$APP_USER" | awk -F: '{print $6}')
if [[ -n "$APP_USER_HOME" && ! -d "$APP_USER_HOME" ]]; then
  log "创建 $APP_USER 的 HOME 目录 $APP_USER_HOME"
  mkdir -p "$APP_USER_HOME"
  chown "$APP_USER:$APP_USER" "$APP_USER_HOME"
  chmod 750 "$APP_USER_HOME"
fi

# ── 2. 日志目录 ────────────────────────────────────────────────────────────
log "准备日志目录 $LOG_DIR"
mkdir -p "$LOG_DIR"
chown "$APP_USER:$APP_USER" "$LOG_DIR"
chmod 750 "$LOG_DIR"

# ── 2.5 APP_DIR 可达性（appuser 需进入并读取打包源码） ─────────────────────
# 若 APP_DIR 在 /root 下，/root 默认 700 阻止 appuser chdir。给 /root 加 o+x
# 仅赋予"可穿越"权限（不可 ls 其内容），保留隐私的同时让子进程能进 APP_DIR。
APP_DIR_PARENT="$(dirname "$APP_DIR")"
if [[ "$APP_DIR_PARENT" == "/root" ]]; then
  current_mode=$(stat -c '%a' /root)
  if [[ "${current_mode: -1}" -lt 1 ]]; then
    log "为 /root 追加 o+x（仅可穿越，不可 ls），让 $APP_USER 能进入 $APP_DIR"
    chmod o+x /root
  fi
fi
log "调整 $APP_DIR 属主为 $APP_USER（递归）"
chown -R "$APP_USER:$APP_USER" "$APP_DIR"

# ── 3. 环境变量文件（包含敏感凭据，强制 600） ──────────────────────────────
if [[ ! -f "$ENV_FILE" ]]; then
  die "缺少 $ENV_FILE
        请先复制范本并填入真实凭据：
          sudo cp $APP_DIR/deploy/ai-chat-service.env.example $ENV_FILE
          sudo chmod 600 $ENV_FILE
          sudo \${EDITOR:-vi} $ENV_FILE"
fi
chown root:"$APP_USER" "$ENV_FILE"
chmod 640 "$ENV_FILE"
log "环境变量文件权限已固化为 root:$APP_USER 640"

# ── 3.5 探测 JAVA_HOME（打包阶段需透传给 sudo；systemd unit ExecStart 也要用） ─
# 必须放在打包之前 + systemd unit 写入之前；--no-package 路径也走这里。
if [[ -z "${JAVA_HOME:-}" ]]; then
  JAVA_BIN=$(command -v java || true)
  if [[ -z "$JAVA_BIN" ]]; then
    die "未找到 java，且 JAVA_HOME 未设置；请先安装 JDK 或 export JAVA_HOME"
  fi
  # readlink -f 解析所有 symlink（/usr/bin/java -> /etc/alternatives/java -> 真实 jdk）
  JAVA_REAL=$(readlink -f "$JAVA_BIN")
  JAVA_HOME=$(dirname "$(dirname "$JAVA_REAL")")
fi
[[ -x "$JAVA_HOME/bin/java" ]] || die "推断出的 JAVA_HOME=$JAVA_HOME 无效（缺 bin/java）"
log "使用 JAVA_HOME=$JAVA_HOME"

# ── 4. 打包（除非 --no-package） ───────────────────────────────────────────
if ! $SKIP_PACKAGE; then
  log "打包 jar（./mvnw -q -DskipTests package）"
  pushd "$APP_DIR" >/dev/null
  # appuser 是 --no-create-home 系统账户，passwd 中的 HOME=/home/appuser 不存在，
  # mvnw 启动时会试图创建 ~/.m2 → Permission denied。把 HOME 覆盖到 APP_DIR，
  # 让 .m2 / .gradle 缓存落在已 chown 给 appuser 的仓库目录内（不污染 / 不要 root）。
  #
  # 另：sudo 默认 env_reset，PATH 和 JAVA_HOME 都会被清掉，必须显式透传。
  sudo -u "$APP_USER" env \
      HOME="$APP_DIR" \
      JAVA_HOME="$JAVA_HOME" \
      PATH="$JAVA_HOME/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin" \
      ./mvnw -q -DskipTests package \
    || die "Maven 打包失败"
  popd >/dev/null
fi

# 打包产物所有权 → APP_USER（systemd 以该用户运行 java -jar）
chown -R "$APP_USER:$APP_USER" "$APP_DIR/target"

JAR_PATH=$(ls -1t $JAR_GLOB 2>/dev/null | head -1 || true)
[[ -n "$JAR_PATH" && -f "$JAR_PATH" ]] || die "找不到 jar：$JAR_GLOB"
log "目标 jar: $JAR_PATH"

# ── 5. systemd unit ───────────────────────────────────────────────────────
# 当 APP_DIR 在 /root 下时 ProtectHome=true 会让 /root 对 unit 不可见，systemd
# 无法 chdir 到 WorkingDirectory（status=200/CHDIR）。仅当 APP_DIR 不在 /root
# 也不在 /home 下时才启用 ProtectHome。
if [[ "$APP_DIR" == /root/* || "$APP_DIR" == /home/* ]]; then
  PROTECT_HOME_LINE="# ProtectHome 已禁用：APP_DIR ($APP_DIR) 位于 /root 或 /home 下"
else
  PROTECT_HOME_LINE="ProtectHome=true"
fi

if ! $SKIP_UNIT; then
  log "写入 systemd unit: $UNIT_FILE"
  cat > "$UNIT_FILE" <<EOF
[Unit]
Description=${APP_NAME} (Spring Boot)
Documentation=file://${APP_DIR}/AGENTS.md
After=network-online.target
Wants=network-online.target
# StartLimit* 必须在 [Unit]（systemd ≥ 230 起才挪到 [Service] 也兼容；放 [Unit] 最稳）
StartLimitIntervalSec=120
StartLimitBurst=5

[Service]
Type=simple
User=${APP_USER}
Group=${APP_USER}
WorkingDirectory=${APP_DIR}
EnvironmentFile=${ENV_FILE}

# JAVA_TOOL_OPTIONS 在 ENV_FILE 中提供完整 JVM flag；这里仅锁定 jar 路径
# 用脚本探测出的 JAVA_HOME/bin/java 而非 /usr/bin/java —— Amazon Corretto 等
# tarball 安装的 JDK 没有 /usr/bin/java 软链，硬编码会导致 status=203/EXEC。
ExecStart=${JAVA_HOME}/bin/java -jar ${JAR_PATH}

# 守护：被杀立即拉起
Restart=always
RestartSec=10s

# cgroup 内存 — 必须 < 物理内存，让 OOM-Killer 命中本进程而非 sshd/postgres
MemoryHigh=${CGROUP_MEMORY_HIGH}
MemoryMax=${CGROUP_MEMORY_MAX}
TasksMax=512
LimitNOFILE=65536

# 安全沙盒（不影响功能，开启免费收益）
NoNewPrivileges=true
ProtectSystem=full
${PROTECT_HOME_LINE}
PrivateTmp=true
ReadWritePaths=${LOG_DIR}

# 日志走 journald（journalctl -u ${APP_NAME} -f 实时查看）
StandardOutput=journal
StandardError=journal
SyslogIdentifier=${APP_NAME}

[Install]
WantedBy=multi-user.target
EOF

  systemctl daemon-reload
fi

# ── 6. 启用并启动 ─────────────────────────────────────────────────────────
log "enable + restart ${APP_NAME}"
systemctl enable "${APP_NAME}.service" >/dev/null
systemctl restart "${APP_NAME}.service"

sleep 3
if systemctl is-active --quiet "${APP_NAME}.service"; then
  log "✅ ${APP_NAME} 已启动"
  systemctl --no-pager status "${APP_NAME}.service" | head -15
  echo
  log "实时日志：journalctl -u ${APP_NAME} -f"
  log "RSS 观察：pmap -x \$(systemctl show -p MainPID --value ${APP_NAME}) | tail -1"
else
  warn "❌ 启动失败，最近 50 行日志："
  journalctl -u "${APP_NAME}.service" -n 50 --no-pager
  exit 1
fi
