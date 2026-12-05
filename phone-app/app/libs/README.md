# phone-app/app/libs

这里需要放小米官方的穿戴 SDK AAR：

```
xms-wearable-lib_1.4_release.aar
SHA-256: 9C40FD1C5409BB948523D503AF71E2978AE522C35636AFE7D64F474C0F6BC195
```

**本仓库不包含该 AAR**（它是小米的 SDK，公开仓库不再分发）。请从官方 interconnect 示例包获取：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools/fetch-wearable-sdk.ps1
```

脚本会下载官方 demo、只解出 AAR、校验 SHA-256 后放到本目录。
AAR 缺失时 Android 构建会报 `Unresolved reference: Wearable`。
