# 轻触 Glide 的第三方组件

轻触 Glide 使用以下四个开源组件完成平板本机无线调试配对和手机辅助授权。下列 SHA-256 对应下载的原始 AAR 或 JAR 文件。各组件的许可、版权和致谢原文随本目录提供，也可以在 APK 的 `assets/third-party/` 目录中查阅。

**本应用使用 SPAKE2-Java 和 spake2-c。这些库及其使用受《GNU 宽通用公共许可证》第 3 版约束。** 请参阅 [LGPL-3.0.txt](LGPL-3.0.txt) 和 [GPL-3.0.txt](GPL-3.0.txt)。下方提供对应版本的源码和原生子模块地址。

## LibADB Android 3.1.1

Glide 使用该库连接设备上的 ADB 服务。上游提供双重许可，本项目选择 Apache-2.0。见 [COPYING](libadb-COPYING.txt) 和 [Apache-2.0](Apache-2.0.txt)。

- [源码与版权声明](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) · [上游许可目录](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1/LICENSES) · [JitPack AAR](https://jitpack.io/com/github/MuntashirAkon/libadb-android/3.1.1/libadb-android-3.1.1.aar)
- SHA-256 `e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58`

Copyright 2021 © Muntashir Al-Islam

**Glide 的修改**　[上游 SslUtils.java](https://github.com/MuntashirAkon/libadb-android/blob/3.1.1/libadb/src/main/java/io/github/muntashirakon/adb/SslUtils.java) 在同一进程中共享第一个 TLS 上下文。[Glide 版本](../../src/io/github/muntashirakon/adb/SslUtils.java) 每次使用传入的密钥对创建独立的 TLS 上下文，避免手机临时授权和接收端本机连接复用彼此的身份。为适配独立 SDK 构建，移除了 AndroidX 的非空注解。[构建脚本](../../tools/prepare_deps.py) 校验原始 AAR 后，仅从构建用的 JAR 中移除被替换的类和两个匿名内部类。

部分源文件另附版权声明和许可。以下按文件列出，与本目录的许可正文合并阅读。

| 源文件 | 上游版权声明 | 适用许可 |
| --- | --- | --- |
| AdbConnection.java、AdbProtocol.java、AdbStream.java | Copyright 2013 Cameron Gutman | [BSD-3-Clause](BSD-3-Clause.txt) 和 Apache-2.0 |
| AdbAuthenticationFailedException.java | Copyright 2020 Sam Palmer | [BSD-3-Clause](BSD-3-Clause.txt) 和 Apache-2.0 |
| PRNGFixes.java | Copyright 2013 Google Inc. | [MIT](MIT.txt) 和 Apache-2.0 |
| AdbMdns.java | Copyright 2020 南宫雪珊<br>Copyright 2022 Muntashir Al-Islam | Apache-2.0 |

## SPAKE2-Java 的 spake2-android 2.2.1

Glide 使用该组件完成无线调试的配对码验证。Android 版包含 Java 接口和原生库 `libspake2.so`。

Copyright (C) 2021 Muntashir Al-Islam

- [Java 与 JNI 源码](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1) · [上游 LGPL-3.0](https://github.com/MuntashirAkon/spake2-java/blob/2.2.1/LICENSE) · [JitPack AAR](https://jitpack.io/com/github/MuntashirAkon/spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar)
- SHA-256 `8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb`
- [spake2-c 原生子模块](https://github.com/MuntashirAkon/spake2-c/tree/0d15933e5ba3e662cb01245a7ac0dc9fca3eac31) 的版本由上游 2.2.1 标签固定。获取源码时请同时检出该子模块。其根目录的许可正文与 [LGPL-3.0.txt](LGPL-3.0.txt) 相同。
- [原生文件的单独版权和许可声明](spake2-c-NOTICES.txt) 保留了各源文件的许可头。SHA-512 相关文件允许使用 [LGPL-2.1](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html) 或更高版本，Glide 随库使用 LGPL-3.0。另见 [Apache-2.0](Apache-2.0.txt) 和 [GNU GPL 第 3 版原文](https://www.gnu.org/licenses/gpl-3.0.txt)。

### 替换 SPAKE2 库并重新构建

1. 从 [Glide 发布页](https://github.com/rover-bor/Glide-Touchpad/releases) 获取与 APK 同一标签的完整源码，按[从源码构建](../../README.md#从源码构建)准备环境。
2. 获取上述 SPAKE2-Java 2.2.1 源码和对应的 spake2-c 子模块。按上游说明构建修改后的 `spake2-android` AAR，保持 Java 和 JNI 接口兼容，并包含目标设备所需的原生库。
3. 在自己的 Glide 工作副本中，将新 AAR 放到 `.build/adbkit/spake2.aar`。在 PowerShell 用 `(Get-FileHash .build/adbkit/spake2.aar -Algorithm SHA256).Hash.ToLowerInvariant()` 计算摘要，只更新 `tools/prepare_deps.py` 中 `spake2.aar` 对应的 SHA-256。
4. 在项目根目录运行 `.\build.ps1`。脚本会用修改后的库重新编译、测试和打包，使用本地密钥签名。可在未安装正式版的测试设备上安装 `build\Glide.apk`，调试修改后的库。自签版本无法直接覆盖其他签名的安装包。

## Bouncy Castle bcprov-jdk15to18 1.81

LibADB 使用 Bouncy Castle 提供的密码学组件。[许可及版权原文](BouncyCastle-LICENSE.txt) 取自此 JAR 的 `org.bouncycastle.LICENSE.licenseText`。

- [上游项目](https://github.com/bcgit/bc-java/tree/r1rv81) · [Maven Central 源码](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81-sources.jar) · [Maven Central JAR](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar)
- SHA-256 `0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e`

## Conscrypt Android 2.5.3

Glide 使用 Conscrypt 提供 TLS 支持。见 [上游 LICENSE](Conscrypt-LICENSE.txt) 和 [上游 NOTICE](Conscrypt-NOTICE.txt)。NOTICE 提及的两份许可分别保存在 [Netty](licenses/LICENSE.netty.txt) 和 [Apache Harmony](licenses/LICENSE.harmony.txt)。

- [源码](https://github.com/google/conscrypt/tree/2.5.3) · [上游 NOTICE](https://github.com/google/conscrypt/blob/2.5.3/NOTICE) · [Maven Central AAR](https://repo.maven.apache.org/maven2/org/conscrypt/conscrypt-android/2.5.3/conscrypt-android-2.5.3.aar)
- SHA-256 `551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1`

Conscrypt 的 `org/conscrypt/conscrypt.properties` 标明了内置 [BoringSSL 的源码版本](https://github.com/google/boringssl/tree/49f0329110a1d93a5febc2bceceedc655d995420)。[BoringSSL 许可原文](BoringSSL-LICENSE.txt) 包含 OpenSSL、SSLeay 等组件的声明。

This product includes software developed by the OpenSSL Project for use in the OpenSSL Toolkit (http://www.openssl.org/).

This product includes cryptographic software written by Eric Young (eay@cryptsoft.com).

This product includes software written by Tim Hudson (tjh@cryptsoft.com).
