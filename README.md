# Theatrical — NeoForge 1.21.1 (Unofficial Port)

> **This is an unofficial, community-made port.** It is **not** affiliated with, endorsed by, or
> supported by the original authors. All credit for the mod itself goes to the original
> Theatrical team — see [Credits & Attribution](#credits--attribution).
>
> **这是一个非官方移植版**，与原作者团队无隶属关系，也未获得其背书或支持。模组本体的全部
> 功劳归原作者团队所有，详见下方的署名与致谢章节。

A port of [Theatrical](https://github.com/theatricalmod/Theatrical) to **Minecraft 1.21.1 /
NeoForge**, built on [Architectury](https://github.com/architectury).

Theatrical is a mod all about adding equipment from the live events industry — tungsten lights,
LEDs, moving heads, sound systems, rigging equipment, stage setups, and lighting control systems.

---

## About this port

This repository is **NeoForge-only**. The upstream multi-loader layout was reduced so that only the
NeoForge target is built:

| | Upstream | This port |
|---|---|---|
| Loaders | Fabric + Forge | **NeoForge only** |
| Minecraft | 1.20.x / in-progress 1.21.x | **1.21.1** |
| Modules | `common`, `fabric`, `forge` | `common`, `neoforge` |

Work done in this port, on top of the upstream `ver/1.21.1` branch:

- Removed the `fabric` and `forge` modules and reworked `settings.gradle` / `build.gradle` so only
  `common` + `neoforge` are built.
- Completed the Minecraft 1.20.2 → 1.21.1 API migration (rendering / vertex API, data components,
  `RegistryFriendlyByteBuf`-based networking, screen input handling, and more).
- Reworked the networking layer for the NeoForge payload system, with full server-side validation,
  thread-safe packet queuing, and dedicated-server safety.
- Fully restored the **Art-Net Interface** block/screen/DMX pipeline and fixed Art-Net / RDM
  networking, thread safety, and singleplayer persistence.
- Ported the **Fixture Focuser** item and focusable light support (`BaseFocusableLightBlock` /
  `FresnelBlockEntity`) with bug fixes over upstream.
- Optimized dynamic lighting (`LightManager` O(1) section lookup + Sodium parallel chunk-meshing
  compatibility), block entity ticking/syncing (dirty-flag lighting desk, client-only raytracing,
  smooth 20 Hz client interpolation), and **Sodium + Iris + Complementary Shaders** rendering
  compatibility (shadow-pass beam skipping, depth-mask clean beams, and smooth `gbuffers_lightning`
  shader routing).
- Added Survival self-drop loot tables and `minecraft:mineable/pickaxe` tags for all blocks.
- Dropped the optional Shimmer compatibility layer (`compat/ModCompat`, `compat/ShimmerCompat`) and
  its mixin plugin hooks.
- Aligned the mod metadata `license` field with the repository `LICENSE` (MIT).

Upstream features, content, textures and assets are unchanged, except for the addition of a
built-in Simplified Chinese language file (`assets/theatrical/lang/zh_cn.json`) and the ported
Fixture Focuser item.

---

## Known issues & notes

- **Client & server version match required:** Theatrical must be installed with the same version on
  both client and server (`MATCH_VERSION`).
- **Art-Net UDP binding:** Art-Net listens on UDP port `6454` on the configured interface IP. Make
  sure no other local application exclusively binds the same IP/port when enabling Art-Net.
- **Shaderpack compatibility (Sodium + Iris + Complementary Shaders):** Opaque fixture models cast
  shadows while translucent beams skip Iris's shadow pass, avoid depth-buffer writes, and route
  through `RENDERTYPE_LIGHTNING_SHADER` (`gbuffers_lightning`) for smooth alpha gradients without
  cave darkening; dynamic lighting works natively with Sodium's parallel chunk mesher.
- **Shimmer compatibility removed:** The optional Shimmer integration from older Minecraft versions
  is not present in this 1.21.1 port; dynamic lighting uses Theatrical's built-in `LightManager`.

---

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| Mod loader | NeoForge 21.1.x (built against 21.1.251) |
| Architectury API | 13.x |
| Java | 21 |

**Required dependency:** [Architectury API](https://www.curseforge.com/minecraft/mc-mods/architectury-api)
(NeoForge, 13.x). The mod will not load without it. It is **not** bundled.

## Installation

1. Install Minecraft 1.21.1 with **NeoForge**.
2. Drop [Architectury API](https://www.curseforge.com/minecraft/mc-mods/architectury-api) (NeoForge 13.x) into your `mods` folder.
3. Drop the Theatrical jar from the [Releases](../../releases) page into your `mods` folder.
4. Launch the game.

## Downloads

Grab the latest jar from the [**Releases**](../../releases) page of this repository:

- `Theatrical-neoforge-<version>+mc1.21.1.jar` — the mod itself.

This port ships a **built-in Simplified Chinese localization** (`assets/theatrical/lang/zh_cn.json`
inside the jar). Set the game language to *简体中文 (Simplified Chinese)* and it applies
automatically — **no separate resource pack is required**.

## Building from source

```bash
# JDK 21 required
./gradlew :neoforge:build
```

The mod jar is produced in `neoforge/build/libs/`. Use the plain
`Theatrical-neoforge-<version>+mc1.21.1.jar` (not `-dev-shadow` or `-sources`) for installation.

To run a development client:

```bash
./gradlew :neoforge:runClient
```

---

## Credits & Attribution

**Original mod — all credit belongs to the Theatrical team:**

- Repository: [theatricalmod/Theatrical](https://github.com/theatricalmod/Theatrical)
- CurseForge: [Theatrical](https://www.curseforge.com/minecraft/mc-mods/theatrical)
- Discord: [Join the Discord](https://discord.gg/7qMs5d6)
- Development streams: [twitch.tv/Rushmead](https://twitch.tv/Rushmead)

Contributors:

- Rushmead
- bright_spark
- FreneticScribbler
- Dumaan089

This port is maintained by [TurboLonely](https://github.com/TurboLonely). Please **do not** report
bugs in this port to the original authors — open an issue in this repository instead. For the
original mod on supported versions, use the upstream CurseForge page.

## License

Licensed under the **MIT License**, the same license as the upstream project.

```
MIT License

Copyright (c) 2025 Stuart Pomeroy
```

See [LICENSE](LICENSE) for the full text. The original copyright notice and permission notice are
retained, as required by the license. If you redistribute this or a modified version, keep the
`LICENSE` file and this attribution intact.

---

## 中文说明

**这是一个非官方移植版**，将 [Theatrical](https://github.com/theatricalmod/Theatrical) 移植到
**Minecraft 1.21.1 + NeoForge**。模组本体由原作者团队开发，版权归其所有（MIT 协议），本仓库
仅为 NeoForge 1.21.1 的适配版本，与原作者团队无关。

**环境要求：** Minecraft 1.21.1、NeoForge 21.1.x、Architectury API 13.x、Java 21。

**安装：** 安装 NeoForge 后，把 Architectury API 与本模组的 jar 一起放进 `mods` 文件夹即可。

**本移植版改动：** 移除 Fabric / Forge 模块（仅保留 NeoForge）、完成 1.21.1 API 迁移与网络层重做、
完整恢复 Art-Net 接口与 RDM 数据链路、移植灯具对焦器（Fixture Focuser）、适配 **Sodium + Iris + Complementary 光影**、
补全全部方块生存掉落表与镐子挖掘标签、移除可选的 Shimmer 兼容层，并进行了动态光源查找 / 方块实体同步 / 渲染性能优化与安全性加固。

**内置汉化：** 本移植版已将简体中文语言文件直接内置进模组 jar
（`assets/theatrical/lang/zh_cn.json`），把游戏语言设为「简体中文」即自动生效，
无需再额外安装任何汉化资源包。

**注意事项：**
- 客户端与服务端必须安装**相同版本**的本模组。
- 启用 Art-Net 时会绑定所选网卡 IP 的 UDP `6454` 端口，请避免与本机其它独占该端口的灯光软件冲突。
- 已针对 **Sodium + Iris + Complementary 光影** 做专门兼容适配（实体灯体正常投射阴影、光束自动跳过光影阴影通道且不污染深度缓冲、光影下平滑渐变不发黑，动态光源原生兼容 Sodium 多线程区块构建）。
- 本移植版不包含旧版的 Shimmer 可选兼容层，动态光源由 Theatrical 自带的 `LightManager` 驱动。

**反馈：** 本移植版的问题请在本仓库提 Issue，请勿打扰原作者。
