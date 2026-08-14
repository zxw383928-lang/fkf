# 方块服：手机基岩版服务器

这是为 Android ARM64 + Termux 制作的 Minecraft 基岩版服务器控制器。服务器运行在手机上，App 提供一键打开、保存关闭、在线人数、局域网地址、日志和常用设置。

## 重要说明

微软官方 Bedrock Dedicated Server 的 Linux 版本是 x86-64，不能在 ARM64 Android 上原生运行。本项目通过 Termux 的 Debian 容器和 Box64 执行官方服务端。因此红石、生物、行为包和世界格式仍来自官方 BDS，但会有一层 CPU 指令转译，性能和发热不如原生 PC。

默认设置针对 12 GB 内存手机：最多 6 人、视距 6、模拟距离 4。建议先按默认值使用。

## 首次使用

在正常打开的 Termux 会话中执行：

```bash
cd /data/data/com.termux/files/home/minecraft-bedrock-phone
./setup.sh
```

然后安装：

`dist/phone-bedrock-server.apk`

在系统设置中打开：

`应用 → 方块服 → 权限 → 其他权限 → 在 Termux 环境中运行命令`

再打开“方块服”，点击“初始化服务端”。初始化会下载 Debian、Box64 和微软官方服务端，约占 1–2 GB，通常需要 5–15 分钟。

## 加入服务器

让玩家与服务器手机连接同一个 Wi-Fi，或连接这台手机开启的热点。在 Minecraft 基岩版中选择：

`游戏 → 服务器 → 添加服务器`

填写 App 显示的局域网 IPv4 地址，端口默认是 `19132`。服务器手机自己游玩时可尝试 `127.0.0.1:19132`，但同时运行客户端会明显增加发热和卡顿。

局域网之外的朋友不能直接使用内网地址。需要在路由器转发 UDP 19132，或另行配置支持 UDP 的公网隧道。网页控制台使用独立的 8787 端口，只应在本机或可信局域网使用，切勿暴露到公网。

## 稳定性建议

- 把 Termux 和“方块服”的电池使用设为“不限制”。
- 运行时保持充电，但避免盖住手机并注意电池温度。
- 使用 5 GHz Wi-Fi；热点模式下，App 显示的热点网关地址通常就是玩家要填的地址。
- 请用 App 的“关闭并保存”，不要强行结束 Termux。
- 世界位于 Termux 的 Debian 容器内：`$PREFIX/var/lib/proot-distro/containers/debian/rootfs/root/mc-bedrock/worlds`。

## 网页控制台

打开服务器时会自动启动本机网页控制台；也可以在 Termux 中手动启动：

```bash
cd /data/data/com.termux/files/home/minecraft-bedrock-phone
./runtime/control.sh web start
```

复制命令输出的完整地址到手机浏览器。地址包含随机令牌，不要分享给别人。控制台可以查看状态、打开/关闭服务器，以及执行 Minecraft 控制台指令和 `say` 消息；自定义输入不会执行手机系统命令。

如果要让同一 Wi-Fi/热点下的另一台设备控制，执行：

```bash
./runtime/control.sh web lan
```

只把输出的完整令牌地址发给可信的人。移动网络地址和公网访问不受支持，也不要把此控制台端口转发到互联网。

关闭网页控制台：

```bash
./runtime/control.sh web stop
```

## 构建 APK

```bash
cd /data/data/com.termux/files/home/minecraft-bedrock-phone
./build.sh
```

源代码只使用 Android SDK API，无第三方 App 依赖。App 通过 Termux 官方 `RUN_COMMAND` Intent 调用固定的 `runtime/control.sh`，服务端本体和世界不会打包进 APK。
