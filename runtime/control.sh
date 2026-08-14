#!/data/data/com.termux/files/usr/bin/bash
set -u

base_dir="$(cd "$(dirname "$0")" && pwd)"
state_file="$base_dir/install.state"
session="mcbedrock"

case "${1:-status}" in
  status)
    exec node "$base_dir/manager.js" status
    ;;
  start)
    if [[ ! -f "$state_file" ]] || [[ "$(cat "$state_file" 2>/dev/null)" == "not_installed" ]]; then
      printf '%s\n' '{"ok":false,"error":"请先初始化服务端"}'
      exit 2
    fi
    # 启动服务器时同时启动本机网页控制台；丢弃网页日志，保持 App 接收的输出为单个 JSON。
    "$base_dir/web-control.sh" start >/dev/null 2>&1 || true
    if tmux has-session -t "$session" 2>/dev/null; then
      printf '%s\n' '{"ok":true,"message":"服务器已经在运行"}'
      exit 0
    fi
    node "$base_dir/manager.js" apply
    : > "$base_dir/last-console.log"
    tmux new-session -d -s "$session" "$base_dir/run-server.sh"
    sleep 1
    if tmux has-session -t "$session" 2>/dev/null; then
      printf '%s\n' '{"ok":true,"message":"服务器正在启动"}'
    else
      printf '%s\n' '{"ok":false,"error":"启动失败，请查看日志"}'
      exit 1
    fi
    ;;
  stop)
    if ! tmux has-session -t "$session" 2>/dev/null; then
      phase="$(cat "$state_file" 2>/dev/null || true)"
      if [[ "$phase" != "not_installed" && "$phase" != "installing" ]]; then
        printf '%s\n' stopped > "$state_file"
      fi
      printf '%s\n' '{"ok":true,"message":"服务器已经关闭"}'
      exit 0
    fi
    tmux send-keys -t "$session" -l "stop"
    tmux send-keys -t "$session" Enter
    for _ in $(seq 1 30); do
      tmux has-session -t "$session" 2>/dev/null || break
      sleep 1
    done
    if tmux has-session -t "$session" 2>/dev/null; then
      tmux capture-pane -p -t "$session" -S -120 > "$base_dir/last-console.log" 2>/dev/null || true
      tmux kill-session -t "$session" 2>/dev/null || true
      printf '%s\n' error > "$state_file"
      printf '%s\n' '{"ok":false,"error":"保存超时，已强制关闭；请检查日志"}'
      exit 1
    fi
    printf '%s\n' stopped > "$state_file"
    printf '%s\n' '{"ok":true,"message":"世界已保存，服务器已关闭"}'
    ;;
  install)
    phase="$(cat "$state_file" 2>/dev/null || true)"
    if [[ "$phase" == "installing" ]]; then
      printf '%s\n' '{"ok":true,"message":"初始化正在进行"}'
      exit 0
    fi
    printf '%s\n' installing > "$state_file"
    setsid "$base_dir/install.sh" worker </dev/null >"$base_dir/install.log" 2>&1 &
    printf '%s\n' "$!" > "$base_dir/install.pid"
    printf '%s\n' '{"ok":true,"message":"已开始初始化，请保持网络连接"}'
    ;;
  configure)
    shift
    exec node "$base_dir/manager.js" configure "$@"
    ;;
  web)
    shift
    exec "$base_dir/web-control.sh" "${1:-start}"
    ;;
  *)
    printf '%s\n' '{"ok":false,"error":"不支持的操作"}'
    exit 2
    ;;
esac
