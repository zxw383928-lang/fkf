#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

project_dir="$(cd "$(dirname "$0")" && pwd)"
properties="$HOME/.termux/termux.properties"

mkdir -p "$HOME/.termux"
touch "$properties"

if grep -Eq '^[[:space:]]*allow-external-apps[[:space:]]*=[[:space:]]*true[[:space:]]*$' "$properties"; then
  printf '%s\n' "Termux 跨应用控制已开启。"
elif grep -Eq '^[[:space:]]*#[[:space:]]*allow-external-apps[[:space:]]*=' "$properties"; then
  sed -i -E 's/^[[:space:]]*#[[:space:]]*allow-external-apps[[:space:]]*=.*/allow-external-apps = true/' "$properties"
  printf '%s\n' "已开启 Termux 跨应用控制。"
else
  printf '\nallow-external-apps = true\n' >> "$properties"
  printf '%s\n' "已开启 Termux 跨应用控制。"
fi

chmod 700 "$project_dir/runtime/control.sh" "$project_dir/runtime/install.sh" \
  "$project_dir/runtime/run-server.sh" "$project_dir/runtime/manager.js"

if command -v termux-reload-settings >/dev/null 2>&1; then
  termux-reload-settings >/dev/null 2>&1 || true
fi

printf '\n%s\n' "准备完成。接下来："
printf '%s\n' "1. 安装 dist/phone-bedrock-server.apk"
printf '%s\n' "2. 系统设置 → 应用 → 方块服 → 权限 → 其他权限"
printf '%s\n' "3. 允许“在 Termux 环境中运行命令”"
printf '%s\n' "4. 打开方块服 App，点击“初始化服务端”"
printf '\n%s\n' "建议同时把 Termux 的电池使用设为“不限制”。"
