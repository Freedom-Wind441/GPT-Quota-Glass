# 发布预览版

首次公开时将仓库根目录推送到 Freedom-Wind441/GPT-Quota-Glass 的 main，保留 .github。先确认 Windows、Linux 两项构建成功。保护 main 和 v* 标签，仅允许维护者发布。

在 GitHub Settings → Environments 创建 release，限制为受保护的版本标签，启用人工审批。在该环境设置 QUOTA_STORE_BASE64（原 PKCS#12 文件的单行 Base64）、QUOTA_SIGNING_PASSWORD 两项 Secret。QUOTA_SIGNING_ALIAS 为可选环境变量，默认 quota。Base64 可逆，切勿粘贴到工单、仓库或日志。签名仅在发布任务使用。

核对 Manifest 和 RELEASE.md 后执行以下命令。

```sh
git tag v0.48.5
git push origin v0.48.5
```

标签触发双系统检查。发布任务从 Linux 作业下载已对齐的 APK，检查包名、版本、原证书和对齐，再发布预览版与校验和。失败时检查首个失败步骤，不能更换签名或跳过检查。发布后下载附件复核 SHA-256，并完成原签名覆盖安装、真实账号和厂商通知测试。
