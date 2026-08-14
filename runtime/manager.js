#!/data/data/com.termux/files/usr/bin/node
"use strict";

const fs = require("fs");
const os = require("os");
const path = require("path");
const dgram = require("dgram");
const { spawnSync } = require("child_process");

const BASE = __dirname;
const CONFIG = path.join(BASE, "config.json");
const DEFAULT_CONFIG = path.join(BASE, "default-config.json");
const STATE = path.join(BASE, "install.state");
const INSTALL_LOG = path.join(BASE, "install.log");
const ROOTFS = "/data/data/com.termux/files/usr/var/lib/proot-distro/containers/debian/rootfs";
const SERVER_DIR = path.join(ROOTFS, "root/mc-bedrock");
const SERVER_PROPERTIES = path.join(SERVER_DIR, "server.properties");

function readJson(file, fallback) {
  try { return JSON.parse(fs.readFileSync(file, "utf8")); } catch (_) { return fallback; }
}

function defaults() { return readJson(DEFAULT_CONFIG, {}); }

function config() { return { ...defaults(), ...readJson(CONFIG, {}) }; }

function writeConfig(next) {
  const temporary = `${CONFIG}.tmp`;
  fs.writeFileSync(temporary, JSON.stringify(next, null, 2) + "\n", { mode: 0o600 });
  fs.renameSync(temporary, CONFIG);
}

function isRunning() {
  return spawnSync("tmux", ["has-session", "-t", "mcbedrock"], { stdio: "ignore" }).status === 0;
}

function localAddresses() {
  const result = [];
  for (const entries of Object.values(os.networkInterfaces())) {
    for (const entry of entries || []) {
      if (entry.family === "IPv4" && !entry.internal && !entry.address.startsWith("169.254.")) {
        result.push(entry.address);
      }
    }
  }
  return [...new Set(result)];
}

function tail(file, lines = 60) {
  try { return fs.readFileSync(file, "utf8").split(/\r?\n/).slice(-lines).join("\n"); }
  catch (_) { return ""; }
}

function consoleLog() {
  if (!isRunning()) return tail(path.join(BASE, "last-console.log"), 60);
  const result = spawnSync("tmux", ["capture-pane", "-p", "-t", "mcbedrock", "-S", "-80"], { encoding: "utf8" });
  return (result.stdout || "").trim().split(/\r?\n/).slice(-60).join("\n");
}

function ping(port, timeout = 900) {
  return new Promise((resolve) => {
    const socket = dgram.createSocket("udp4");
    const packet = Buffer.alloc(33);
    packet[0] = 0x01;
    packet.writeBigInt64BE(BigInt(Date.now()), 1);
    Buffer.from("00ffff00fefefefefdfdfdfd12345678", "hex").copy(packet, 9);
    packet.writeBigInt64BE(BigInt.asIntN(64, BigInt(Date.now()) * 1000n), 25);
    const timer = setTimeout(() => { socket.close(); resolve(null); }, timeout);
    socket.once("message", (message) => {
      clearTimeout(timer);
      socket.close();
      try {
        if (message[0] !== 0x1c || message.length < 35) return resolve(null);
        const length = message.readUInt16BE(33);
        const fields = message.subarray(35, 35 + length).toString("utf8").split(";");
        resolve({
          motd: fields[1] || "Minecraft Server",
          protocol: fields[2] || "",
          version: fields[3] || "",
          players: Number(fields[4] || 0),
          maxPlayers: Number(fields[5] || 0),
          world: fields[7] || ""
        });
      } catch (_) { resolve(null); }
    });
    socket.send(packet, port, "127.0.0.1", (error) => {
      if (error) { clearTimeout(timer); socket.close(); resolve(null); }
    });
  });
}

function applyProperties(cfg) {
  const values = {
    "server-name": cfg.serverName,
    "gamemode": cfg.gameMode,
    "difficulty": cfg.difficulty,
    "allow-cheats": String(cfg.allowCheats),
    "max-players": String(cfg.maxPlayers),
    "server-port": String(cfg.port),
    "server-portv6": String(cfg.port + 1),
    "view-distance": String(cfg.viewDistance),
    "tick-distance": String(cfg.tickDistance),
    "online-mode": "true",
    "allow-list": "false"
  };
  const lines = fs.existsSync(SERVER_PROPERTIES)
    ? fs.readFileSync(SERVER_PROPERTIES, "utf8").split(/\r?\n/)
    : [];
  const seen = new Set();
  const next = lines.map((line) => {
    const index = line.indexOf("=");
    if (index <= 0 || line.startsWith("#")) return line;
    const key = line.slice(0, index);
    if (!(key in values)) return line;
    seen.add(key);
    return `${key}=${values[key]}`;
  });
  for (const [key, value] of Object.entries(values)) if (!seen.has(key)) next.push(`${key}=${value}`);
  fs.writeFileSync(SERVER_PROPERTIES, next.join("\n") + "\n");
}

function validateInteger(value, min, max, label) {
  const number = Number(value);
  if (!Number.isInteger(number) || number < min || number > max) throw new Error(`${label} 必须在 ${min}–${max} 之间`);
  return number;
}

async function status() {
  const cfg = config();
  const running = isRunning();
  let phase = "not_installed";
  try { phase = fs.readFileSync(STATE, "utf8").trim() || phase; } catch (_) {}
  if (phase === "installing") {
    try {
      const pid = Number(fs.readFileSync(path.join(BASE, "install.pid"), "utf8").trim());
      process.kill(pid, 0);
    } catch (_) {
      phase = "error";
      fs.writeFileSync(STATE, "error\n");
    }
  }
  if (running) phase = "running";
  else if (phase === "running") phase = "stopped";
  const info = running ? await ping(cfg.port) : null;
  const log = phase === "installing" || phase === "error" ? tail(INSTALL_LOG, 60) : consoleLog();
  process.stdout.write(JSON.stringify({
    ok: true,
    state: phase,
    reachable: !!info,
    players: info ? info.players : 0,
    maxPlayers: info ? info.maxPlayers : cfg.maxPlayers,
    version: info ? info.version : "",
    motd: info ? info.motd : cfg.serverName,
    addresses: localAddresses(),
    port: cfg.port,
    config: cfg,
    log
  }));
}

function configure(args) {
  if (isRunning()) throw new Error("请先关闭服务器再修改设置");
  if (args.length !== 8) throw new Error("设置参数不完整");
  const serverName = String(args[0]).trim().replace(/[\r\n=]/g, " ").slice(0, 60);
  if (!serverName) throw new Error("服务器名称不能为空");
  const gameModes = ["survival", "creative", "adventure"];
  const difficulties = ["peaceful", "easy", "normal", "hard"];
  if (!gameModes.includes(args[5])) throw new Error("游戏模式无效");
  if (!difficulties.includes(args[6])) throw new Error("难度无效");
  const next = {
    ...config(), serverName,
    maxPlayers: validateInteger(args[1], 1, 30, "最大人数"),
    viewDistance: validateInteger(args[2], 4, 32, "视距"),
    tickDistance: validateInteger(args[3], 4, 12, "模拟距离"),
    port: validateInteger(args[4], 1024, 65534, "端口"),
    gameMode: args[5], difficulty: args[6], allowCheats: args[7] === "true"
  };
  writeConfig(next);
  applyProperties(next);
  process.stdout.write(JSON.stringify({ ok: true, message: "设置已保存" }));
}

async function main() {
  const command = process.argv[2] || "status";
  if (command === "status") return status();
  if (command === "configure") return configure(process.argv.slice(3));
  if (command === "apply") { const cfg = config(); writeConfig(cfg); applyProperties(cfg); return; }
  throw new Error("未知操作");
}

main().catch((error) => {
  process.stdout.write(JSON.stringify({ ok: false, error: error.message || String(error) }));
  process.exitCode = 1;
});
