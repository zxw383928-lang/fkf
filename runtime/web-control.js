#!/data/data/com.termux/files/usr/bin/node
"use strict";

const fs = require("fs");
const http = require("http");
const os = require("os");
const path = require("path");
const { spawnSync } = require("child_process");

const BASE = __dirname;
const PORT = Number(process.env.MC_WEB_PORT || 8787);
const BIND = process.env.MC_WEB_BIND || "127.0.0.1";
const TOKEN_FILE = path.join(BASE, "web.token");
const CONTROL = path.join(BASE, "control.sh");
const TOKEN = fs.existsSync(TOKEN_FILE) ? fs.readFileSync(TOKEN_FILE, "utf8").trim() : require("crypto").randomBytes(18).toString("hex");
if (!fs.existsSync(TOKEN_FILE)) fs.writeFileSync(TOKEN_FILE, TOKEN + "\n", { mode: 0o600 });

function json(res, code, value) {
  const body = JSON.stringify(value);
  res.writeHead(code, { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" });
  res.end(body);
}

function html(res) {
  const body = `<!doctype html><html lang="zh-CN"><meta name="viewport" content="width=device-width,initial-scale=1"><meta charset="utf-8"><title>方块服控制台</title>
<style>body{margin:0;background:#f4f1e8;color:#18231a;font-family:system-ui,-apple-system,sans-serif}.wrap{max-width:720px;margin:auto;padding:22px}.card{background:white;border-radius:20px;padding:20px;margin:12px 0;box-shadow:0 4px 18px #183b2514}h1{margin:0;font-size:28px}.muted{color:#647064}.status{font-size:20px;font-weight:700}.dot{color:#42a84e}.grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.btn{border:0;border-radius:12px;padding:14px;font-weight:700;font-size:15px;background:#3a8b46;color:white}.danger{background:#ae3d32}.small{background:#e7eee2;color:#23482a}.row{display:flex;gap:8px;margin-top:10px}.row input{min-width:0;flex:1;padding:13px;border:1px solid #cbd6c9;border-radius:10px;font-size:15px}.log{white-space:pre-wrap;background:#19261b;color:#d3e1d4;padding:14px;border-radius:12px;min-height:180px;font:12px monospace;overflow:auto}.cmd{display:flex;flex-wrap:wrap;gap:8px}.cmd button{border:1px solid #cbd6c9;background:#edf3ea;border-radius:10px;padding:10px;color:#23482a}.hint{font-size:12px;color:#647064}</style>
<div class="wrap"><h1>方块服控制台</h1><p class="muted">手机基岩服务器 · 只在本机开放</p><div class="card"><div id="state" class="status">正在读取…</div><p id="info" class="muted">—</p><div class="grid"><button class="btn" onclick="power('start')">打开服务器</button><button class="btn danger" onclick="power('stop')">关闭并保存</button></div></div><div class="card"><b>常用指令</b><div class="cmd" style="margin-top:12px"><button onclick="send('list')">查看玩家</button><button onclick="send('time set day')">白天</button><button onclick="send('time set night')">夜晚</button><button onclick="send('weather clear')">晴天</button><button onclick="send('weather rain')">下雨</button><button onclick="send('save hold')">暂停保存</button><button onclick="send('save resume')">恢复保存</button></div><div class="row"><input id="say" placeholder="给玩家发送消息，例如：服务器五分钟后重启"><button class="btn small" onclick="say()">发送消息</button></div><div class="row"><input id="custom" placeholder="自定义指令，例如：op Steve 或 give Steve diamond 1"><button class="btn small" onclick="custom()">执行指令</button></div><p class="hint">自定义指令只发送到 Minecraft 控制台，不会执行手机系统命令。请不要把带令牌的地址分享给不可信的人。</p></div><div class="card"><b>日志</b><div id="log" class="log">—</div></div></div>
<script>const token=new URLSearchParams(location.search).get('token')||localStorage.mcToken||'';localStorage.mcToken=token;async function api(path,opt={}){opt.headers={...(opt.headers||{}),'x-mc-token':token,'content-type':'application/json'};let r=await fetch(path,opt);let j=await r.json();if(!r.ok)throw Error(j.error||'请求失败');return j}async function refresh(){try{let j=await api('/api/status');document.querySelector('#state').innerHTML=(j.state==='running'?'<span class="dot">●</span> 服务器运行中':'● 服务器已关闭');document.querySelector('#info').textContent='玩家 '+j.players+'/'+j.maxPlayers+' · 端口 '+j.port+' · '+j.addresses.join(', ');document.querySelector('#log').textContent=j.log||'暂无日志'}catch(e){document.querySelector('#state').textContent=e.message}}async function power(a){try{await api('/api/'+a,{method:'POST'});setTimeout(refresh,900)}catch(e){alert(e.message)}}async function send(command){try{let j=await api('/api/command',{method:'POST',body:JSON.stringify({command})});if(!j.ok)throw Error(j.error||'指令发送失败');alert(j.message||'已发送');refresh()}catch(e){alert(e.message)}}async function say(){let v=document.querySelector('#say').value.trim();if(v)await send('say '+v);document.querySelector('#say').value=''}async function custom(){let v=document.querySelector('#custom').value.trim();if(v)await send(v.replace(/^\\//,''));document.querySelector('#custom').value=''}refresh();setInterval(refresh,3000)</script></html>`;
  res.writeHead(200, { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" }); res.end(body);
}

function authorized(req) { return req.headers["x-mc-token"] === TOKEN || new URL(req.url, `http://${BIND}:${PORT}`).searchParams.get("token") === TOKEN; }

function runControl(args) {
  const r = spawnSync(CONTROL, args, { encoding: "utf8", timeout: 45000 });
  let output = (r.stdout || "").trim();
  try { return JSON.parse(output); } catch (_) { return { ok: r.status === 0, message: output || r.stderr || "操作完成" }; }
}

function runConsole(command) {
  const r = spawnSync("tmux", ["has-session", "-t", "mcbedrock"], { stdio: "ignore" });
  if (r.status !== 0) return { ok: false, error: "服务器当前未运行" };
  spawnSync("tmux", ["send-keys", "-t", "mcbedrock", "-l", command]);
  spawnSync("tmux", ["send-keys", "-t", "mcbedrock", "Enter"]);
  return { ok: true, message: "指令已发送：" + command };
}

function body(req) { return new Promise((resolve, reject) => { let data = ""; req.on("data", x => { data += x; if (data.length > 8192) reject(new Error("请求太大")); }); req.on("end", () => resolve(data)); req.on("error", reject); }); }

const server = http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url, `http://${BIND}:${PORT}`);
    if (url.pathname === "/" && req.method === "GET") return html(res);
    if (!authorized(req)) return json(res, 401, { ok: false, error: "令牌无效，请使用带 token 的地址" });
    if (url.pathname === "/api/status" && req.method === "GET") return json(res, 200, runControl(["status"]));
    if (url.pathname === "/api/start" && req.method === "POST") return json(res, 200, runControl(["start"]));
    if (url.pathname === "/api/stop" && req.method === "POST") return json(res, 200, runControl(["stop"]));
    if (url.pathname === "/api/command" && req.method === "POST") {
      const input = JSON.parse(await body(req));
      const command = String(input.command || "").trim();
      if (!command || command.length > 160) return json(res, 400, { ok: false, error: "指令为空或太长" });
      if (command.startsWith("say ")) {
        const message = command.slice(4).replace(/[\r\n]/g, " ").trim();
        if (!message || message.length > 120) return json(res, 400, { ok: false, error: "消息长度无效" });
        return json(res, 200, runConsole("say " + message));
      }
      return json(res, 200, runConsole(command));
    }
    json(res, 404, { ok: false, error: "不存在的路径" });
  } catch (e) { json(res, 500, { ok: false, error: e.message || String(e) }); }
});

server.listen(PORT, BIND, () => {
  console.log(`网页控制台：http://${BIND}:${PORT}/?token=${TOKEN}`);
  if (BIND !== "127.0.0.1") console.log("警告：控制台已对局域网开放，请不要把地址分享给不可信的人。");
});
