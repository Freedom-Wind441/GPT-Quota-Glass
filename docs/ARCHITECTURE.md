# 当前架构

应用使用 Java8 和原生 Android Views，SDK31–36。AndroidManifest.xml 是版本和组件清单的权威来源。

| 责任 | 生产所有者 | 边界 |
| --- | --- | --- |
| 领域 | core/：QuotaSnapshot、QuotaHistory、PlatformSession 等 | 仅 Java 标准库，无 Android、数据库或 JSON |
| 协调 | repository/QuotaRepository | 只消费领域协议、不可变结果与注入时钟/缓存/来源 |
| 协议解析 | data/：OpenAI、Claude、Gemini、SessionToken | Core + org.json，无网络、存储、UI |
| 平台组装 | PlatformRegistry、PlatformController、AndroidPlatformSession、三个 Session | 每个会话拥有登录/读取/清理/恢复；请求号、工厂、页面和设置入口集中注册 |
| Android 宿主 | MainActivity | 生命周期、导航、窗口、手势与短期页面状态；页面构建委托给各 Page |
| 页面 | HomePage、SettingsPage、WizardPage、AccountPage、PageUi 及原记录/分析页面 | 不直接发 HTTP、开 SQLite 或读写 secret token |
| 网络与凭据 | QueryClient/ClaudeWebTransport/统计Client；Vault/ClaudeOrgVault；各 WebActivity | HTTPS/主框架白名单；浏览器进程独立；凭据不进入公开快照 |
| 存储 | Store、QuotaHistoryStore、ClaudeHistoryStore、GeminiStore、SnapshotFile | SharedPreferences 各进程自有；SQLite独立锁；文件原子替换 |
| 外观与文案 | UiPreferences、UiStrings、UiStyle/ThemeColors、控件 | 主进程单向发布白名单；子进程加载不可变快照；精确词条/整句模板 |
| 系统展示 | SystemSurfaces、ROM适配器、通知、小组件 | 消费只读快照与 revision；不把应用内预览当OEM实际呈现 |

保留根包是兼容决策，不宣称已拆成物理 Gradle 模块。`architecture-roles.json` 枚举每个根包类的责任，构建拒绝未登记的类、表现层传输/数据库/secret访问、非所有者 SQLite/HTTP 或凭据写入。Core/Data/Repository 另有现存包边界检查。完整迁包需要独立评估，不依赖改目录名声称解耦。

Store.readFrame 在账户锁内同时读取不可变快照、version 和 generation，随后释放锁再构造 View。嵌套渲染共享该帧；QuotaRevision.capture 保留同一份帧身份，不能用新版本标签包装旧数据。QueryState 在自身入口执行同一锁纪律。SQLite事务及prune仅使用数据库锁；提交前后短暂检查账户身份，旧账户写入回滚。

主界面普通刷新保留窗口根、背景和Dock；替换内容时保存滚动与匹配控件的焦点。ViewTreeState 同时校验类型及 id/语义，不把旧焦点恢复到另一项操作。向导/结构变化允许重建窗口内容。主机检查无法证明全部 TalkBack/IME 和GPU表现。

:claude 与 :gemini 使用独立WebView数据目录。跨进程仅传递请求代次、非凭据读数和外观意图；SnapshotFile 写临时文件、fsync 后原子替换，限制256KiB。Gemini/Claude主进程恢复读取公开成功快照；取消/失败保留上次成功，显式清理写墓碑。浏览器凭据仍由各进程的Cookie/Keystore所有者处理。

PlatformRegistry 同时参与 AppFeatures 注册。添加平台要提供领域数据/解析器、Session适配器、渲染与必要的引导资源；不提供动态下载插件或任意跨平台额度加总。

后台任务所有权：UiQueryTask 单执行器及 finally 释放；历史数据库单工作队列；网络/浏览器请求受账户、Activity或请求代次约束。无障碍回调只抓取有界树并提交后台存储/展示工作。延迟展示仍必须经过版本门槛。


Gemini 的后台任务运行在现有 `:gemini`，使用该进程的 WebView 数据目录和官方用量页脚本。任务绑定已提交读数的摘要与采集时间，账号发生变化或页面要求登录时暂停后台读取，前台读取优先。记录由同一进程写入按账户隔离的原子文件，发布当前快照前先写入历史。主进程读取公开观测，按窗口派生剩余和本机消耗，向系统组件发布时只使用额度、时间和展示文本。
