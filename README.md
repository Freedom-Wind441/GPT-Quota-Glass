<div align="center">
<img src="res/mipmap-nodpi/ic_launcher.webp" width="88" alt="Quota Glass">
<h1>Quota Glass</h1>

See remaining AI subscription quota and reset times on your Android home screen.

[English](README.md) · [简体中文](README.zh-CN.md) · [MIT](LICENSE) · [Releases](https://github.com/Freedom-Wind441/GPT-Quota-Glass/releases)

</div>

<!-- version:start -->
Current candidate: **V0.48.5 / 485** · `com.shwan.quotaglass` · Android 12+ (API 31–36).
<!-- version:end -->

## Start with a refresh

Choose a provider during setup, connect your own account and refresh manually. Compare the account, percentage and reset time with the provider’s usage page before enabling alerts or adding a widget.

| Question | View | What the number means |
| --- | --- | --- |
| How much is left? | Overview and widgets | Remaining quota per reported window. Missing readings stay unknown |
| How much did I use? | Local history | Percentage-point changes between comparable readings. Gaps and resets limit coverage |
| When will access return? | Notifications | Reset times prompt a new check. Android may delay background refresh |

ChatGPT / Codex, Claude and Gemini expose different fields. Gemini reads the Apps usage page, separate from Developer API billing. Page changes and expired sessions can interrupt readings. ColorOS and HyperOS notification surfaces depend on the device and still need field verification.

## Installation and privacy

Choose a signed APK from Releases and compare it with SHA256SUMS. If no build is published, follow the source instructions below. Use only accounts you are authorized to access. Remove identifiers, cookies, tokens and personal screenshots from bug reports. This project is independent of the service providers.

## Build

JDK 21 · Python 3.12 · Node.js 22 · Android SDK 36

```sh
python -m pip install fonttools Pillow numpy skia-python
python -X utf8 tools/bootstrap.py
python -X utf8 tools/build.py
```

The default APK is unsigned. Sign it before installation. A different certificate prevents an in-place upgrade.

[Architecture](docs/ARCHITECTURE.md) · [Validation](docs/v0485/VALIDATION.md) · [Publishing](docs/RELEASING.md) · [Third-party notices](assets/THIRD_PARTY_NOTICES.txt)
