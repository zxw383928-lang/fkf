#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

base_dir="$(cd "$(dirname "$0")" && pwd)"
state_file="$base_dir/install.state"
rootfs="$PREFIX/var/lib/proot-distro/containers/debian/rootfs"
server_dir="$rootfs/root/mc-bedrock"
api_url="https://net-secondary.web.minecraft-services.net/api/v1.0/download/links"

fail() {
  printf '%s\n' error > "$state_file"
  rm -f "$base_dir/install.pid"
  printf '\n初始化失败（第 %s 行）。可在 App 中查看本日志。\n' "$1"
}
trap 'fail $LINENO' ERR

printf '%s\n' installing > "$state_file"
printf '%s\n' "[1/6] 检查手机架构与空间"
[[ "$(uname -m)" == "aarch64" ]] || { printf '%s\n' "仅支持 ARM64 手机"; exit 1; }

printf '%s\n' "[2/6] 安装 Termux 运行组件"
pkg install -y proot-distro tmux curl jq unzip ca-certificates

printf '%s\n' "[3/6] 准备 Debian 容器"
if [[ ! -x "$rootfs/bin/sh" ]]; then
  if [[ -d "$rootfs" ]]; then
    broken_dir="$PREFIX/var/lib/proot-distro/containers/debian.incomplete.$(date +%Y%m%d%H%M%S)"
    mv "$PREFIX/var/lib/proot-distro/containers/debian" "$broken_dir"
    printf '%s\n' "检测到不完整 Debian，已移到：$broken_dir"
  fi
  proot-distro install debian
fi

printf '%s\n' "[4/6] 安装 ARM64 转译组件 Box64"
proot-distro login debian -- /bin/bash -lc \
  'export DEBIAN_FRONTEND=noninteractive; apt-get update; apt-get install -y box64 ca-certificates'

printf '%s\n' "[5/6] 下载官方 Minecraft 基岩版服务端"
download_url="$(curl -fsSL "$api_url" | jq -r '.result.links[] | select(.downloadType=="serverBedrockLinux") | .downloadUrl' | head -n1)"
[[ -n "$download_url" && "$download_url" != "null" ]]
archive="$base_dir/bedrock-server.zip"
curl --http1.1 -A "Mozilla/5.0" -fL --retry 5 --retry-all-errors --connect-timeout 20 --max-time 1800 --progress-bar "$download_url" -o "$archive"
mkdir -p "$server_dir"
unzip -oq "$archive" -d "$server_dir"
mv "$archive" "$base_dir/bedrock-server.zip.completed"
chmod +x "$server_dir/bedrock_server"

printf '%s\n' "[6/6] 应用服务器设置并完成自检"
node "$base_dir/manager.js" apply
test -x "$server_dir/bedrock_server"
printf '%s\n' stopped > "$state_file"
rm -f "$base_dir/install.pid"
printf '%s\n' "初始化完成。现在可以回到 App 打开服务器。"
