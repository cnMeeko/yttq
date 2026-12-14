# 签名证书（务必保留）

这个目录里的 `skyweather.jks` 是云图天气的**固定签名证书**，本地构建和 GitHub Actions 都用它签名。

## 为什么必须留着

Android 只允许「同签名」的 APK 覆盖安装。应用内的 OTA 更新（设置 → 软件更新）下载的是 Releases 里的包，如果签名对不上，安装器会直接报「应用未安装 / 签名不一致」，更新就断了。所以：

- **不要删除、不要重新生成这个文件**
- 换电脑、换 CI 时都要把它一起带走
- 一旦丢失，之后所有包都装不上老版本，用户必须先卸载再装（城市和卡片设置会丢）

## 证书信息

| 项 | 值 |
|---|---|
| 文件 | `keystore/skyweather.jks`（JKS，RSA 2048，有效期 10000 天） |
| 别名 alias | `skyweather` |
| 库口令 storePassword | `skyweather2026` |
| 密钥口令 keyPassword | `skyweather2026` |
| 主体 DN | `CN=SkyWeather, OU=Meeko, O=Meeko, L=Zhangzhou, ST=Fujian, C=CN` |
| SHA-256 指纹 | `F1:CF:6A:8F:39:92:D9:BE:65:80:12:04:3B:74:68:FB:7C:F9:5D:55:3F:E3:91:3A:CC:45:7C:67:A9:87:74:FE` |

对应 `app/build.gradle`：

```groovy
signingConfigs {
    release {
        storeFile file("../keystore/skyweather.jks")
        storePassword "skyweather2026"
        keyAlias "skyweather"
        keyPassword "skyweather2026"
    }
}
```

## 校验方法

```bash
# 看证书指纹
keytool -list -v -keystore keystore/skyweather.jks -storepass skyweather2026 -alias skyweather

# 看某个 APK 用的是不是这套证书
apksigner verify --print-certs app-release.apk
```

两边的 `SHA-256 digest` 一致（`f1cf6a8f3992d9be…874fe`），才能互相覆盖安装。

> 仓库是公开的，所以这套口令等同于公开。自己用、发给自己和朋友没问题；如果以后要上应用商店或做成商业分发，请换一套私有 keystore，并注意换签名后老用户需要卸载重装一次。