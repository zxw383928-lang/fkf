#!/data/data/com.termux/files/usr/bin/bash
set -u
base_dir="$(cd "$(dirname "$0")" && pwd)"
pid_file="$base_dir/web-control.pid"
log_file="$base_dir/web-control.log"
mode="${1:-start}"
case "$mode" in
  start)
    if [[ -f "$pid_file" ]] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then echo "网页控制台已经运行"; exit 0; fi
    setsid env MC_WEB_BIND=127.0.0.1 node "$base_dir/web-control.js" >> "$log_file" 2>&1 < /dev/null &
    echo "$!" > "$pid_file"
    sleep 1
    cat "$log_file" | tail -n 2
    ;;
  lan)
    if [[ -f "$pid_file" ]] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then echo "网页控制台已经运行"; exit 0; fi
    setsid env MC_WEB_BIND=0.0.0.0 node "$base_dir/web-control.js" >> "$log_file" 2>&1 < /dev/null &
    echo "$!" > "$pid_file"
    sleep 1
    token="$(cat "$base_dir/web.token")"
    printf '%s\n' "局域网控制台令牌地址："
    addresses="$(ifconfig 2>/dev/null | awk '
      /^[^[:space:]].*:/ { iface=$1; sub(/:$/, "", iface) }
      /[[:space:]]inet / {
        if (iface !~ /^(lo|ccmni|rmnet|tun|vgate|dummy)/ && $2 !~ /^127\\./) print $2
      }
    ' | sort -u)"
    if [[ -z "$addresses" ]]; then
      printf '%s\n' "当前没有发现 Wi-Fi/热点地址，请先开启热点或连接 Wi-Fi。"
    else
      for address in $addresses; do
        printf 'http://%s:8787/?token=%s\n' "$address" "$token"
      done
    fi
    ;;
  stop)
    if [[ -f "$pid_file" ]]; then kill "$(cat "$pid_file")" 2>/dev/null || true; mv "$pid_file" "$pid_file.stopped"; fi
    echo "网页控制台已关闭"
    ;;
  status)
    if [[ -f "$pid_file" ]] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then cat "$log_file" | tail -n 2; else echo "网页控制台未运行"; fi
    ;;
  *) echo "用法：web-control.sh start|lan|stop|status"; exit 2;;
esac
