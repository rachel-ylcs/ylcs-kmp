---
title: Rachel 开发向导
description: Rachel 的 Kotlin Multiplatform、Compose UI、客户端与原生服务端、Native Compose Desktop 和 OpenHarmony 开发指南。
hide:
  - navigation
  - toc
nostatistics: true
---

<div class="rc-hero">
  <div class="rc-hero__content">
    <div class="rc-eyebrow rc-hero__eyebrow">Kotlin Multiplatform · Compose Multiplatform</div>
    <h1 class="rc-hero__title">Rachel 框架<br><span class="rc-grad">开发向导</span></h1>
    <p class="rc-hero__lede">
      使用 Kotlin 共享应用逻辑和 Compose 界面，通过 Gradle 模板选择目标、声明依赖和生成产物。仓库内的银临茶舍展示客户端、原生服务端与平台入口如何接入同一套框架。
    </p>
    <div class="rc-hero__actions">
      <a class="rc-btn rc-btn--primary" href="start/"><span>快速开始</span><span>→</span></a>
      <a class="rc-btn" href="build/"><span>构建与发布</span><span>→</span></a>
      <a class="rc-btn" href="https://yinlin.love/"><span>银临茶舍 APP</span><span>↗</span></a>
    </div>
    <div class="rc-hero__meta">
      <span class="rc-chip rc-chip--accent">Android</span>
      <span class="rc-chip">iOS</span>
      <span class="rc-chip">OpenHarmony</span>
      <span class="rc-chip">Windows</span>
      <span class="rc-chip">Linux</span>
      <span class="rc-chip">macOS</span>
      <span class="rc-chip">Web</span>
      <span class="rc-chip">Server</span>
    </div>
  </div>
  <div class="rc-hero__visual">
    <div class="rc-hero__frame">
      <div class="rc-hero__frame-inner">
        <img src="assets/title-hero.png" alt="Rachel 主题人物与流苏插画" loading="eager">
      </div>
    </div>
  </div>
</div>

<div class="rc-metrics">
  <div class="rc-metric">
    <span class="rc-metric__value">{{ rachel_version }}</span>
    <span class="rc-metric__label">当前文档对应的 Rachel 版本</span>
  </div>
  <div class="rc-metric">
    <span class="rc-metric__value">CMP</span>
    <span class="rc-metric__label">共享 Compose 界面与页面生命周期</span>
  </div>
  <div class="rc-metric">
    <span class="rc-metric__value">Native</span>
    <span class="rc-metric__label">Native Compose Desktop 与鸿蒙移植</span>
  </div>
  <div class="rc-metric">
    <span class="rc-metric__value">MIT</span>
    <span class="rc-metric__label">开源许可</span>
  </div>
</div>

<div class="rc-section">
  <div class="rc-section__head">
    <div>
      <div class="rc-kicker">框架能力</div>
      <h2 class="rc-section__title">核心能力与模块边界</h2>
      <p class="rc-section__desc">以下能力均由独立模块提供。目标平台、依赖导出与资源范围由模块构建脚本定义，应用可按需引入。</p>
    </div>
  </div>
  <div class="rc-feature-grid">
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v18M3 12h18"/><circle cx="12" cy="12" r="8"/></svg></div>
      <h3>多平台目标</h3>
      <p>共享客户端可面向 Android、iOS、OpenHarmony、Web 和桌面。Web 包含 JS 与 WasmJS，桌面提供 JVM 与 Kotlin/Native 两种路径。</p>
    </div>
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M4 17 10 5l6 12"/><path d="M6.5 13h7"/><path d="M17 5v12"/></svg></div>
      <h3>平台移植</h3>
      <p>Native Compose 和 OpenHarmony 通过各自的桥插件接入。根版本目录选择上游版本，适配源码与补丁集中维护在 <code>ylcs-adaptation/</code>。</p>
    </div>
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M8 6 3 12l5 6"/><path d="m16 6 5 6-5 6"/><path d="M13 4l-2 16"/></svg></div>
      <h3>Compose UI 与导航</h3>
      <p>主题、组件、页面生命周期与导航由 Compose 模块提供，图片加载、媒体和平台视图可按需求接入。</p>
    </div>
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg></div>
      <h3>模块化依赖</h3>
      <p><code>runtime</code>、<code>core</code>、<code>foundation</code> 和 <code>platform</code> 提供共享运行能力、文件网络与平台接口。应用按功能选择模块。</p>
    </div>
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2 4 6v6c0 5 3.4 8.4 8 10 4.6-1.6 8-5 8-10V6l-8-4Z"/><path d="m9 12 2 2 4-4"/></svg></div>
      <h3>前后端共享契约</h3>
      <p>客户端引擎与 Kotlin/Native 服务端使用共享契约组织 HTTP、文件传输和 WebSocket。MySQL 与 Redis 客户端可独立引用。</p>
    </div>
    <div class="rc-feature">
      <div class="rc-feature__icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v18"/><path d="M5 8h14"/><path d="M5 16h14"/><circle cx="5" cy="8" r="2"/><circle cx="19" cy="8" r="2"/><circle cx="5" cy="16" r="2"/><circle cx="19" cy="16" r="2"/></svg></div>
      <h3>构建与发布约定</h3>
      <p>Gradle 模板统一声明源集、依赖、运行入口与分发任务。应用安装包、Web 站点和 Maven 库分别走对应的交付流程。</p>
    </div>
  </div>
</div>

<div class="rc-section">
  <div class="rc-section__head">
    <div>
      <div class="rc-kicker">分层结构</div>
      <h2 class="rc-section__title">模块分层与依赖方向</h2>
      <p class="rc-section__desc">应用按需组合 Compose UI、客户端与服务端能力。各模块通过自己的源集声明和依赖来覆盖目标平台。</p>
    </div>
    <a class="rc-section__more" href="module/">查看模块全景 →</a>
  </div>
  <div class="rc-board">
    <div class="rc-board__head">
      <span>仓库模块与构建工程</span>
    </div>
    <div class="rc-arch">
      <div class="rc-arch__layer">
        <span class="rc-arch__label">App</span>
        <span class="rc-arch__chips">
          <span class="rc-arch__chip rc-arch__chip--accent">业务模块</span>
          <span class="rc-arch__chip">Gallery</span>
          <span class="rc-arch__chip">ModernScreen</span>
          <span class="rc-arch__chip">Server</span>
        </span>
      </div>
      <div class="rc-arch__layer">
        <span class="rc-arch__label">UI</span>
        <span class="rc-arch__chips">
          <span class="rc-arch__chip rc-arch__chip--cyan">theme</span>
          <span class="rc-arch__chip">ui</span>
          <span class="rc-arch__chip">screen</span>
          <span class="rc-arch__chip">app</span>
          <span class="rc-arch__chip">image</span>
          <span class="rc-arch__chip">platform-view</span>
          <span class="rc-arch__chip">components</span>
        </span>
      </div>
      <div class="rc-arch__layer">
        <span class="rc-arch__label">C / S</span>
        <span class="rc-arch__chips">
          <span class="rc-arch__chip rc-arch__chip--gold">cs:core</span>
          <span class="rc-arch__chip">client-engine</span>
          <span class="rc-arch__chip">server-engine</span>
          <span class="rc-arch__chip">mysql-client · redis-client</span>
        </span>
      </div>
      <div class="rc-arch__layer">
        <span class="rc-arch__label">Core</span>
        <span class="rc-arch__chips">
          <span class="rc-arch__chip">runtime · core</span>
          <span class="rc-arch__chip">foundation</span>
          <span class="rc-arch__chip">filesystem</span>
          <span class="rc-arch__chip">network</span>
          <span class="rc-arch__chip">startup</span>
          <span class="rc-arch__chip">parsers</span>
        </span>
      </div>
      <div class="rc-arch__layer">
        <span class="rc-arch__label">平台</span>
        <span class="rc-arch__chips">
          <span class="rc-arch__chip">ffi</span>
          <span class="rc-arch__chip">POSIX · Win32 · macOS</span>
          <span class="rc-arch__chip">native-compose</span>
          <span class="rc-arch__chip">open-harmony</span>
        </span>
      </div>
    </div>
    <div class="rc-board__note"><i></i>应用与示例位于 <code>ylcs-app/</code>，框架库位于 <code>ylcs-module/</code>。构建规则由 <code>build-logic/</code> 提供。</div>
  </div>
</div>

<div class="rc-section">
  <div class="rc-section__head">
    <div>
      <div class="rc-kicker">阅读路径</div>
      <h2 class="rc-section__title">按任务选择阅读路径</h2>
      <p class="rc-section__desc">各章可独立阅读。初次接触 Rachel 时，建议先完成快速开始，再按实际开发目标进入对应章节。</p>
    </div>
  </div>
  <div class="rc-path-grid">
    <a class="rc-path" href="start/">
      <h3>建立应用</h3>
      <p>环境、模块依赖、共享应用、平台入口与运行打包。</p>
      <span class="rc-path__arrow">进入快速开始 →</span>
    </a>
    <a class="rc-path" href="ui/">
      <h3>编写界面</h3>
      <p>主题、组件、导航、浮层、自适应布局与平台视图。</p>
      <span class="rc-path__arrow">进入 UI 框架 →</span>
    </a>
    <a class="rc-path" href="build/">
      <h3>配置构建</h3>
      <p>选择 Gradle 模板，配置源集，查找运行、打包与发布任务。</p>
      <span class="rc-path__arrow">进入构建体系 →</span>
    </a>
    <a class="rc-path" href="native/adaptation/">
      <h3>接入平台移植</h3>
      <p>配置 Native Compose Desktop 和 OpenHarmony，准备工具链并消费平台工件。</p>
      <span class="rc-path__arrow">查看移植入口 →</span>
    </a>
  </div>
</div>

<div class="rc-section">
  <div class="rc-section__head">
    <div>
      <div class="rc-kicker">在线资源</div>
      <h2 class="rc-section__title">组件、导航与 API 在线示例</h2>
      <p class="rc-section__desc">以下页面由当前源码生成，与手写指南分开维护。阅读对应章节时可结合在线页面核对实际行为与签名。</p>
    </div>
  </div>
  <div class="rc-eco-grid">
    <a class="rc-eco rc-eco--gallery" href="https://rachel-ylcs.github.io/ylcs-kmp/overrides/gallery/" target="_blank" rel="noopener">
      <div class="rc-eco__top"><span class="rc-eco__icon">UI</span><span class="rc-eco__external">↗</span></div>
      <h3>Rachel UI Gallery</h3>
      <p>组件交互、主题切换、布局与浮层示例。</p>
      <span class="rc-eco__link">打开在线示例 →</span>
    </a>
    <a class="rc-eco rc-eco--nav" href="https://rachel-ylcs.github.io/ylcs-kmp/overrides/modern-screen/" target="_blank" rel="noopener">
      <div class="rc-eco__top"><span class="rc-eco__icon">NAV</span><span class="rc-eco__external">↗</span></div>
      <h3>Modern Navigation</h3>
      <p>导航策略、参数传递、页面恢复与嵌套宿主示例。</p>
      <span class="rc-eco__link">打开导航示例 →</span>
    </a>
    <a class="rc-eco rc-eco--api" href="https://rachel-ylcs.github.io/ylcs-kmp/overrides/dokka/" target="_blank" rel="noopener">
      <div class="rc-eco__top"><span class="rc-eco__icon">API</span><span class="rc-eco__external">↗</span></div>
      <h3>模块 API 参考</h3>
      <p>由 Dokka 生成的公开 API。通用版和 OpenHarmony 版可在 API 站内切换。</p>
      <span class="rc-eco__link">打开 API 参考 →</span>
    </a>
  </div>
</div>
