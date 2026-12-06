# 第三方组件许可声明（NOTICE）

基岩工坊本体为自有代码；以下第三方组件以 **MIT 许可证** 被打包/内联进应用。
版权归各自权利人所有。MIT 许可证全文见各组件仓库。

## 种子引擎（P1）

- **cubiomes / seedmaps-engine-wasm 0.1.0**（预编译 Cubiomes WASM）
  - 许可证：MIT
  - 上游：[Cubitect/cubiomes](https://github.com/Cubitect/cubiomes)
  - 用途：Java 版群系、结构位置、出生点、史莱姆区块等查询（不含基岩存档）。

## NBT 编解码（P2）

- **prismarine-nbt 2.8.0**
  - 许可证：MIT
  - 来源：[PrismarineJS/prismarine-nbt](https://github.com/PrismarineJS/prismarine-nbt)
- **protodef 1.19.0**
  - 许可证：MIT，Copyright (c) 2018 ProtoDef-io
  - 来源：[ProtoDef-io/ProtoDef](https://github.com/ProtoDef-io/ProtoDef)

## 皮肤 3D 预览（P3）

- **skinview3d 3.4.2**
  - 许可证：MIT，Copyright (c) 2014-2018 Kent Rasmussen
  - 来源：[bs-community/skinview3d](https://github.com/bs-community/skinview3d)
- **three.js 0.156.0**（由 skinview3d bundle 内联带入）
  - 许可证：MIT，Copyright © 2010-2023 three.js authors
  - 来源：[mrdoob/three.js](https://github.com/mrdoob/three.js)

## 不随仓库分发的内容

- 签名证书 `yangku.jks`（私钥）不入库，避免被用于伪造更新包。
- 构建中间产物、临时打包脚本与历史 APK 不在本仓库分发范围内。
