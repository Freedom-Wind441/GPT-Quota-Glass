<div align="center">
<img src="res/mipmap-nodpi/ic_launcher.webp" width="88" alt="Quota Glass">
<h1>Quota Glass</h1>

在 Android 桌面查看 AI 订阅的剩余额度与重置时间。

[English](README.md) · [简体中文](README.zh-CN.md) · [MIT](LICENSE) · [Releases](https://github.com/Freedom-Wind441/GPT-Quota-Glass/releases)

</div>

<!-- version:start -->
当前候选：**V0.48.5 / 485** · `com.shwan.quotaglass` · Android 12 起（API31–36）。
<!-- version:end -->

## 从一次刷新开始

在首次设置中选择平台，按该平台的提示连接账号，再手动刷新。对照服务商用量页核实账号、剩余比例与重置时间后，再添加桌面组件或打开提醒。

| 使用场景 | 在哪里看 | 如何理解 |
| --- | --- | --- |
| 还可以用多久 | 首页与小组件 | 额度比例和重置倒计时分别展示。未读到的窗口保持未知 |
| 最近消耗多少 | 本机记录 | 同一窗口的连续读数之差，以百分点计。中断与跨周期会造成缺口 |
| 什么时候恢复 | 更新与通知 | 到达重置时间后重新确认。系统省电策略可能延迟刷新 |

支持 ChatGPT / Codex、Claude 和 Gemini，平台可用字段不同。Gemini 读取 Apps 网页用量，不包含 Developer API 账单。网页改版或会话过期会影响读取。ColorOS 流体云与 HyperOS 展示取决于系统支持，实际效果仍待真机确认。

## 安装与隐私

从 Releases 中选择签名 APK，核对同版 SHA256SUMS。若尚无附件，请按下方说明构建。只连接本人获准使用的账号。提交问题时请移除账号、Cookie、令牌和个人截图。本项目独立维护，与各服务商无隶属关系。

## 构建

JDK 21 · Python 3.12 · Node.js 22 · Android SDK 36

```sh
python -m pip install fonttools Pillow numpy skia-python
python -X utf8 tools/bootstrap.py
python -X utf8 tools/build.py
```

默认输出未签名 APK，安装前需要签名。自行签名的构建无法覆盖原签名版本。

[Architecture](docs/ARCHITECTURE.md) · [Validation](docs/v0485/VALIDATION.md) · [Publishing](docs/RELEASING.md) · [Third-party notices](assets/THIRD_PARTY_NOTICES.txt)
