# 发布与在线升级

v1.5.0 起，手机端支持应用内检查更新、下载 APK、校验签名并调起系统安装器。更新不依赖服务器，默认使用 GitHub Releases 的两个固定资产：

- `lvdong-<versionName>.apk`
- `update.json`

## 一、版本号规则

- 每个对外版本 `versionCode` 必须 +1（`phone-app/app/build.gradle.kts`）。
- `versionName` 只用于展示，建议与 tag 一致，例如 `1.7.0` / `v1.7.0`。
- 对外的 APK 必须用 `lvdong` keystore 的 **release** 签名（当前 debug/release 共用同一签名，但正式发布用 release）。
- 换 keystore 后，旧版本无法在线升级，必须卸载重装；不要随意更换。

## 二、推荐：GitHub Actions 自动发布（不用每次贴 token）

仓库已提供 [`.github/workflows/release.yml`](../.github/workflows/release.yml)：

- 推送 `v*` tag 时自动构建；
- 自动跑 `testDebugUnitTest`、`lintDebug`、`assembleRelease`；
- 用仓库 secrets 里的 keystore 签名；
- 自动生成 `update.json` 并创建 GitHub Release、上传 APK。

### 1. 只配置一次 Secrets

在 GitHub 仓库 **Settings → Secrets and variables → Actions → New repository secret** 添加：

| Secret | 内容 |
|---|---|
| `KEYSTORE_BASE64` | `phone-app/keystore/lvdong.jks` 的 Base64 单行 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | `lvdong` |
| `KEY_PASSWORD` | key 密码 |

生成 Base64（在仓库根目录执行，**不要把输出贴到聊天/仓库**）：

```powershell
[Convert]::ToBase64String(
  [IO.File]::ReadAllBytes("phone-app/keystore/lvdong.jks")
) | Set-Clipboard
```

> keystore 和密码只存在 GitHub Secrets 中；workflow 运行结束后临时文件会被销毁。
> 如果 keystore 密码含特殊字符，建议在 GitHub 里直接粘贴，不要写进脚本。

### 2. 以后发布只做三件事

```powershell
# 1. 改 phone-app/app/build.gradle.kts：versionCode +1，versionName 改成新版本
# 2. 提交
git add -A
git commit -m "release: v1.8.0"

# 3. 打 tag 并推送；GitHub Actions 自动发布
git tag v1.8.0
git push origin main v1.8.0
```

大约几分钟后：

- Actions 页面出现绿色对勾；
- Releases 出现 `v1.8.0`、APK、`update.json`；
- 手机端「软件更新」可检测到新版本。

**不需要**再提供个人 token，也不会把 token 发给任何人。

> workflow 会校验 tag 与 APK 的 `versionName` 一致；如果忘记改
> `build.gradle.kts`，构建会失败而不是发错版本。首次添加 workflow 前已经存在的 tag
> 不会自动补发，需要手动跑一次旧流程或重新打一个新 tag。

### 3. 如果不想用 Actions

安装 GitHub CLI 并登录一次，后续由本机 `gh` 使用系统凭据，也不需要每次贴 token：

```powershell
winget install --id GitHub.cli
gh auth login
```

然后仍可用 `tools/publish-update.ps1`（当前脚本读 `GITHUB_TOKEN` 环境变量）或直接用
`gh release create` 上传 APK 和 `update.json`。

---

## 三、手动构建发布包（本地）

```powershell
cd phone-app
.\gradlew.bat :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

构建前确认：

- `versionCode` 比线上版本大。
- `versionName` 正确。
- 本机 `keystore.properties` 指向正式 keystore。

## 四、手动生成清单并发布

如果不用 Actions，设置一次性 GitHub Token（只需 `repo` 权限，不要写进仓库）：

```powershell
$env:GITHUB_TOKEN = "<你的 token>"
```

然后：

```powershell
pwsh -File tools/publish-update.ps1 `
  -Apk C:\lvdong\phone-app\app\build\outputs\apk\release\app-release.apk `
  -Tag v1.7.0 `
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

## 五、清单格式

```json
{
  "schema": 1,
  "packageName": "com.lvdong.fit",
  "versionCode": 6,
  "versionName": "1.7.0",
  "minSupportedVersionCode": 5,
  "apkUrl": "https://github.com/CarryPOi/lvdong/releases/download/v1.7.0/lvdong-1.7.0.apk",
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

## 六、默认源与国内镜像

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

## 七、首次升级注意

- **v1.4.0 没有更新器**：必须手动安装一次 v1.5.0；之后才能在线升级。
- 升级走系统安装器，需要用户点「安装」；Android 侧载应用不支持静默安装。
- 首次安装需要允许「安装未知应用」；可在系统设置里给「律动」授权。
- 训练进行中不弹更新、不允许安装；结束训练后再更新。

## 八、本地联调

1. 安装当前版本（例如 v1.7.0）。
2. 把新 APK 与 `update.json` 放到 `dist/`。
3. 启动本地服务器：

```powershell
python -m http.server 8000 --directory dist
```

4. debug 包设置更新源为 `http://10.0.2.2:8000/update.json`（模拟器访问宿主机）。
5. 设置 → 检查更新 → 下载 → 安装。
6. 反向用例：改坏 `sha256`、用不同签名 APK、低版本清单、断网，均应明确报错。
