# 反重力汉化 (AgyZh)

适用于 **Google Antigravity 安卓端**（`com.google.android.apps.antigravity`）的现代 **libxposed API 101 / 102** 中文汉化模块。

> **说明**：本模块为自用小工具，顺手开源分享给大家；已在 **红米 K100 Pro Max** 以及 **vivo X Fold5** 上实测均正常运行无问题。特别感谢 [@NoxiousKoala1](https://github.com/NoxiousKoala1) 提供的图标设计灵感与用量倒计时修复！
> **框架要求**：LSPosed 2.x（支持 Modern Xposed API 101 / 102；旧版 LSPosed 1.9.x 请安装 `v1.2.1`）。

## 功能特性

- **全面升级 Modern libxposed API 101/102（v1.3.0 新增）**：
  - 彻底告别已废弃的 Legacy API 与 `XSharedPreferences`，不再触发 LSPosed 管理器「此模块使用了已废弃且即将移除的功能」黄色警告。
  - 使用官方 `XposedService` 与 `RemotePreferences` 跨进程通道，在设置页修改开关、翻译 API 或自定义词典后**实时热同步，无需重启 Antigravity 即可生效**。
- **专属自适应图标与独立设置页**：
  - 全新应用图标（基于官方 Antigravity 图标 + 蓝底「汉」字角标，完整适配圆角矩形与圆形裁切）。
  - 安装后可直接从**手机桌面**或 **LSPosed 管理器模块页**打开图形化设置界面（支持浅色/深色自动跟随系统，也可在设置里一键隐藏桌面图标）。
- **可自定义多引擎实时机翻（4 个免费免 Key 通道 + 国内/主流大模型 API 一键预设）**：
  - **4 个免费免 Key 通道**：**Google 翻译**（默认）、**微软 Edge 翻译**（国内直连极速）、**字节火山翻译**（国内直连）、**MyMemory 翻译**（备用），全部免账号开箱即用。
  - **国内/主流大模型 API 一键预设（OpenAI 兼容）**：内置 **DeepSeek、智谱 GLM（官方免费模型）、硅基流动、通义千问、腾讯混元（官方免费模型）、豆包火山方舟、Kimi、Gemini、OpenAI** 9 大快捷预设，点选自动填好官方地址和模型名，只需粘贴 API Key 即可使用（亦支持自定义中转站与 System Prompt）。
  - **DeepLX & DeepL 官方 API**：支持自建 DeepLX 及 DeepL Free / Pro Key。
  - **内置「在线测试翻译」与「一键清空机翻缓存」**：改完 API 当场测试连通与耗时，不再盲猜。
- **全量官方 UI 词典（1,420+ 条）+ 可视化自定义词典**：
  - 完整覆盖首页、设备列表、设置、用量限额与倒计时、外观、权限、插件市场、新建运行、对话菜单、轮次活动（思考过程外壳）、审批弹窗与引导页。
  - 设置页内置**自定义词典编辑器**（每行一条 `原文=译文`，优先级最高），随时改译法或写成 `原文=原文` 保护专有名词不被机翻。
- **三层深度拦截 + 输入框防错位保护**：
  - 支持 `Resources`、`TextView`（译完自动原位刷新）与 `StaticLayout / BoringLayout` 排版层拦截，自动识别 `Editable` / 选区光标并放行输入框，避免输入英文时光标错位。

## 使用步骤

1. 下载并安装最新版 APK。
2. 打开 **LSPosed 管理器 → 模块 → 反重力汉化 (AgyZh)**，打开「启用模块」开关，确认作用域已勾选 **Antigravity**（`com.google.android.apps.antigravity`）。
3. 强行停止并重新打开 Antigravity 即可生效。
4. 如需调整开关、切换/自定义翻译 API 或添加个人词条，直接点桌面 **「反重力汉化」** 图标（或在 LSPosed 模块页点击设置入口）即可随时配置。

## 进阶兼容（可选）

模块同样向下兼容外部目录配置：

```text
/sdcard/Android/data/com.google.android.apps.antigravity/files/
```

- 可选放置外部 `zh_CN.json` 批量扩展词典（设置页自定义词典优先级最高）。
- 在设置页开启「收集未翻译文本」（或手动建空文件 `agy_zh_dump`）后，未命中的英文会记入同目录的 `untranslated.txt`。

## 注意事项

- 本模块仅做界面文本本地化显示，不修改任何账号状态或订阅逻辑。
- 仅在开启「自动实时机翻」时，才将未命中静态词典的英文长句发往你所选的翻译接口（可随时在设置页关闭或改用本地/私有 API）。
- 开源协议：MIT License。
