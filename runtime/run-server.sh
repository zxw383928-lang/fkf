#!/data/data/com.termux/files/usr/bin/bash
set -u

base_dir="$(cd "$(dirname "$0")" && pwd)"
state_file="$base_dir/install.state"

printf '%s\n' running > "$state_file"
termux-wake-lock >/dev/null 2>&1 || true

proot-distro login debian --shared-tmp -- /bin/bash -lc \
  'cd /root/mc-bedrock && exec env LD_LIBRARY_PATH=. BOX64_LOG=0 box64 ./bedrock_server'
result=$?

tmux capture-pane -p -t mcbedrock -S -120 > "$base_dir/last-console.log" 2>/dev/null || true
if [[ "$result" -eq 0 ]]; then
  printf '%s\n' stopped > "$state_file"
else
  printf '%s\n' error > "$state_file"
fi
termux-wake-unlock >/dev/null 2>&1 || true
exit "$result"
