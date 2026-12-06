# 发布与在线升级

v1.5.0 起，手机端支持应用内检查更新、下载 APK、校验签名并调起系统安装器。更新不依赖服务器，默认使用 GitHub Releases 的两个固定资产：

- `lvdong-<versionName>.apk`
- `update.json`

## 一、版本号规则

- 每个对外版本 `versionCode` 必须 +1（`phone-app/app/build.gradle.kts`）。
- `versionName` 只用于展示，建议与 tag 一致，例如 `1.5.0` / `v1.5.0`。
- 对外的 APK 必须用 `lvdong` keystore 的 **release** 签名（当前 debug/release 共用同一签名，但正式发布用 release）。
- 换 keystore 后，旧版本无法在线升级，必须卸载重装；不要随意更换。

## 二、构建发布包

```powershell
cd phone-app
.\gradlew.bat :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

构建前确认：

- `versionCode` 比线上版本大。
- `versionName` 正确。
- 本机 `keystore.properties` 指向正式 keystore。

## 三、生成清单并发布

设置一次性 GitHub Token（只需 `repo` 权限，不要写进仓库）：

```powershell
$env:GITHUB_TOKEN = "<你的 token>"
```

然后：

```powershell
pwsh -File tools/publish-update.ps1 `
  -Apk C:\lvdong\phone-app\app\build\outputs\apk\release\app-release.apk `
  -Tag v1.5.0 `
  -Notes "新增应用内在线升级`n修复训练页细节"
```

> 如果仓库路径含中文，`aapt` 可能报 `Illegal byte sequence`。请用 ASCII 软链接路径
> （例如 `C:\lvdong`）传入 `-Apk`，脚本内部会用 `Resolve-Path` 的 ASCII 路径调用 `aapt`。

脚本会：

1. 用 `aapt` 读取包名/versionCode/versionName。
2. 计算 SHA-256 与大小。
3. 生成 `dist/update.json`。
4. 创建/复用 GitHub Release，上传 APK 与 `update.json`（同名资产会先删除）。
5. 打印默认清单地址。

没有 token 时脚本只生成 `dist/update.json` 和 APK 副本，并打印手动上传步骤；也可以直接在 GitHub 网页创建 Release 上传这两个资产。

## 四、清单格式

```json
{
  "schema": 1,
  "packageName": "com.lvdong.fit",
  "versionCode": 6,
  "versionName": "1.6.0",
  "minSupportedVersionCode": 5,
  "apkUrl": "https://github.com/CarryPOi/lvdong/releases/download/v1.6.0/lvdong-1.6.0.apk",
  "sha256": "<64位hex>",
  "sizeBytes": 9900000,
  "publishedAt": "2026-12-10T10:00:00+08:00",
  "changelog": ["新增…", "修复…"],
  "mandatory": false
}
```

- `versionCode` 必须大于当前安装版本才会提示。
- `minSupportedVersionCode` 大于当前版本时显示“重要更新”。
- APK 必须 HTTPS；debug 本地测试允许 `http://10.0.2.2`。
- App 会校验包名、versionCode、SHA-256 和 **APK 签名是否与已安装版本一致**；签名不一致会拒绝安装。

## 五、默认源与国内镜像

默认清单：

```
https://github.com/CarryPOi/lvdong/releases/latest/download/update.json
```

GitHub 在国内可能不稳定。设置页「更新源」可填任意 HTTPS 清单地址，例如：

- 阿里云 OSS / 腾讯云 COS / Cloudflare R2 上的 `update.json` + APK；
- Gitee Release 资产（需把 `apkUrl` 指向 Gitee 下载地址）；
- 自建静态站。

自定义源只需保证：

1. `update.json` 可匿名 GET；
2. `apkUrl` 可匿名下载；
3. 两者都是 HTTPS（debug 本地测试除外）。

## 六、首次升级注意

- **v1.4.0 没有更新器**：必须手动安装一次 v1.5.0；之后才能在线升级。
- 升级走系统安装器，需要用户点「安装」；Android 侧载应用不支持静默安装。
- 首次安装需要允许「安装未知应用」；可在系统设置里给「律动」授权。
- 训练进行中不弹更新、不允许安装；结束训练后再更新。

## 七、本地联调

1. 安装当前版本（例如 v1.5.0）。
2. 把新 APK 与 `update.json` 放到 `dist/`。
3. 启动本地服务器：

```powershell
python -m http.server 8000 --directory dist
```

4. debug 包设置更新源为 `http://10.0.2.2:8000/update.json`（模拟器访问宿主机）。
5. 设置 → 检查更新 → 下载 → 安装。
6. 反向用例：改坏 `sha256`、用不同签名 APK、低版本清单、断网，均应明确报错。
