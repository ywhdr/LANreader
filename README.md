# LANreader

纯粹、现代的 [LANraragi](https://github.com/Difegue/LANraragi) 纯原生 Android 浏览与阅读客户端。

## 核心特性

- **纯谷歌原生 Material 3 体验**：100% Jetpack Compose + Material You 动态取色 + Edge-to-Edge 全屏 + Navigation 3 + 平板/折叠屏自适应导航（`NavigationSuiteScaffold`）+ 纯黑 OLED 主题。
- **在线直连 + 轻量本地缓存**：直连 LANraragi `/api/search` + Jetpack Paging 3 分页加载，万级书库秒开；本地仅轻量缓存搜索历史、权重标签词库、最近阅读与图片磁盘缓存。
- **浏览与搜索**：
  - 网格 / 列表双视图、分类横向快切、排序与状态筛选（未读 / 隐藏已读完 / 聚合 Tankoubon 单行本）、服务端随机推荐。
  - 标签自动补全（支持 `namespace:tag`、多词精确匹配与 `-tag` 排除）、点击详情标签直达搜索。
- **高性能阅读器**：
  - 按需取页 + 智能前后页预加载。
  - **单页超清分块缩放**（Telephoto + `BitmapRegionDecoder`，LTR / RTL 日漫方向）、**Webtoon 条漫连续竖滑**（自动识别 `webtoon` 标签）、**横屏原生双页渲染**（Compose 并排渲染，零 Bitmap 拼接与落盘开销，支持封面单页偏移）。
  - 沉浸式控制条、拖动实时缩略图预览、目录/分卷（ToC）跳转、音量键翻页、屏幕常亮、支持展示 LANraragi 页面批注（Stamps）。
- **进度与云端收藏同步**：
  - 防抖双向同步服务端阅读进度并自动清除 `isnew` 标记。
  - 直连 LANraragi 原生云端书签分类（`/api/categories/bookmark_link`），支持一键创建或绑定已有静态分类，与 Web 端实时同步。
- **多服务器与反代支持**：支持保存并一键切换多个服务器配置、子路径部署、No-Fun Mode 鉴权与自定义 HTTP Headers。
- **应用内更新**：支持从 GitHub Releases 自动或手动检查新版本、流式显示下载进度并一键拉起系统安装器（同时支持公开仓库直连与私有仓库 PAT 鉴权）。

## 构建步骤

### 环境要求
- JDK 17+
- Android SDK（`compileSdk 36`，`minSdk 26`）

### 本地编译
```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK
./gradlew assembleRelease
```

构建产物位于 `app/build/outputs/apk/`。

## 使用说明

1. 安装并打开 **LANreader**，进入「设置」→「添加」配置你的 LANraragi 服务器地址（例如 `http://your-server.local:3000` 或 `https://manga.example.com/lrr`）。
2. 若服务端开启密码或 No-Fun Mode，请填入 **API Key**；如经反向代理访问，可按需添加自定义 HTTP Headers。
3. 点击「测试连接」验证通过后保存，即可开始浏览、搜索、阅读并同步进度与云端收藏。
