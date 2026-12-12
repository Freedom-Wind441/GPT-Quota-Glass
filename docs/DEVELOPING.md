# 构建与验证

依赖：JDK21、Python3.12、SDK36/build-tools36.0.0、ECJ3.41.0、org.json20250517；主机渲染检查另用fonttools/Pillow/numpy/skia-python。`tools/bootstrap.py` 下载固定版本；Java工具校验SHA256。可通过ANDROID_SDK_ROOT、ECJ_JAR、JSON_JAR指定已安装版本。

```sh
python -m pip install fonttools Pillow numpy skia-python
python -X utf8 tools/bootstrap.py
bash build.sh
python -X utf8 tools/lint.py
python -X utf8 tests/audit/run.py
python -X utf8 tests/frame/run.py
python -X utf8 tests/release_host.py
```

Windows运行 `./bootstrap-windows.ps1`、`./build-windows.ps1`，与Linux执行同一build.py/build-plan.json。最后两项旧套件适配仍使用Bash，CI仅在Linux运行。CI的Windows任务切换zh-CN、禁用Python UTF8默认并设置GBK输出，再运行显式编码资源/边界脚本及PowerShell入口；此配置不代表本环境实际运行了Windows。

生产编译使用UTF-8、Java8目标和ECJ -failOnWarning。API31兼容调用的废弃抑制仅放在相关方法，不关闭全局警告。主机测试用SDK过滤jar去除java/javax/org.json，以免JDK模块冲突；APK仍编译于原Android bootclasspath。

输出在build/和上层deliverables/。版本取自Manifest，README标记由tools/version_docs.py核对。签名环境变量：QUOTA_SIGNING_STORE、QUOTA_SIGNING_ALIAS、QUOTA_SIGNING_PASSWORD。签名后核验证书、zipalign和包名/SDK；不提供凭据时只生成明确标记的未签名构建。

| 检查 | 能验证的风险 | 不覆盖 |
| --- | --- | --- |
| build.py的领域/解析/差分/布局规则 | Java兼容、协议边界、不可变结果、规则回归 | 真实网络账户及系统展示 |
| tests/audit/run.py | 生产Session/Controller结果链、原子文件、外观快照、备份、异常后重试 | Android生命周期、真实Keystore/WebView |
| tests/frame/run.py | 生产Store/QuotaRevision短锁、版本归属、过期拒绝 | GPU与主线程耗时实测 |
| release_host.py | HTTP/SQLite/通知/记录分析/控件/CPU光学等风险，每项隔离 | Android/OEM框架实际交付 |
| instrumentation/NativeAudit | 安装后可执行的真实Main重建、子进程外观与系统返回 | 真实登录成功率与OEM通知模板 |

`release_host.py`先在临时副本建立明确依赖，再为每个命令复制同一份种子；输出仅复制日志到build/validation。前后哈希核对src/res/assets/tests/docs未被改变。不可用历史报告中的通过数为本版背书。

原生测试：先成功构建主APK，再运行 `python -X utf8 tools/build-instrumentation.py`。使用原签名环境可签测试APK。安装主APK和测试APK后执行 `am instrument -w com.shwan.quotaglass.audit/com.shwan.quotaglass.NativeAudit`。该套件临时改测试偏好、启动历史页并恢复原值；建议在专用测试设备使用。V0.48.4 的验收仅编译该套件。

Gemini 网页读数、账号状态和读取超时可用 `bash tests/gemini/run.sh` 和 `bash tests/gemini-ui-host/run.sh` 单独复核。当前报告为 [V0.48.5 验证](v0485/VALIDATION.md)。历史报告保留原有测试口径。


V0.48.5 增加 Gemini 额度领域契约、后台读取的生产 JobService 主机回归及 Android 组件验收。复核范围、运行结果和未验证项见 [V0.48.5 验证](v0485/VALIDATION.md)。
