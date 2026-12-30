---
title: 银临茶舍
description: 晚安，好梦。银临茶舍：听歌，看现场，和同好坐到散场。Android、iOS、鸿蒙、Windows、Linux、macOS、网页版与服务端均已稳定。
template: landpage.html
---

<div class="yl-app" id="yl-app">
  <span class="yl-anchor" id="download" aria-hidden="true"></span>
  <div class="yl-stage" id="yl-stage">
    <canvas id="yl-canvas" aria-hidden="true"></canvas>
    <div class="yl-fallback" aria-hidden="true"></div>
  </div>
  <div class="yl-grain" aria-hidden="true"></div>
  <div class="yl-shade" aria-hidden="true"></div>
  <div class="yl-leaves" aria-hidden="true" data-weather="snow">
    <i style="--x:6%;--d:16s;--dl:-2s;--s:7px;--w:58px;--o:.55"></i>
    <i style="--x:16%;--d:21s;--dl:-9s;--s:5px;--w:-74px;--o:.5"></i>
    <i style="--x:27%;--d:17s;--dl:-13s;--s:8px;--w:44px;--o:.52"></i>
    <i style="--x:38%;--d:23s;--dl:-5s;--s:4px;--w:-48px;--o:.46"></i>
    <i style="--x:49%;--d:19s;--dl:-16s;--s:6px;--w:66px;--o:.42"></i>
    <i style="--x:58%;--d:25s;--dl:-1s;--s:4px;--w:-52px;--o:.4"></i>
    <i style="--x:69%;--d:16s;--dl:-11s;--s:8px;--w:38px;--o:.55"></i>
    <i style="--x:78%;--d:24s;--dl:-7s;--s:6px;--w:-66px;--o:.5"></i>
    <i style="--x:88%;--d:18s;--dl:-15s;--s:7px;--w:54px;--o:.58"></i>
    <i style="--x:94%;--d:26s;--dl:-4s;--s:5px;--w:-40px;--o:.44"></i>
    <i style="--x:11%;--d:9.5s;--dl:-7s;--s:10px;--w:84px;--o:.5"></i>
    <i style="--x:34%;--d:11s;--dl:-3s;--s:9px;--w:-72px;--o:.46"></i>
    <i style="--x:62%;--d:8.5s;--dl:-9s;--s:11px;--w:96px;--o:.52"></i>
    <i style="--x:83%;--d:10.5s;--dl:-5.5s;--s:8px;--w:-62px;--o:.48"></i>
    <i style="--x:21%;--d:28s;--dl:-19s;--s:4px;--w:30px;--o:.5"></i>
    <i style="--x:44%;--d:30s;--dl:-12s;--s:4px;--w:-26px;--o:.48"></i>
    <i style="--x:74%;--d:27s;--dl:-22s;--s:5px;--w:34px;--o:.54"></i>
    <i style="--x:92%;--d:15s;--dl:-8s;--s:9px;--w:-88px;--o:.44"></i>
    <i style="--x:52%;--d:12.5s;--dl:-6s;--s:7px;--w:52px;--o:.5"></i>
    <i style="--x:2%;--d:20s;--dl:-17s;--s:6px;--w:-36px;--o:.46"></i>
  </div>

  <header class="yl-top">
    <a class="yl-brand" href="./" aria-label="银临茶舍 · 首页">
      <span class="yl-brand__mark"><img src="assets/logo.webp" alt="" width="38" height="38" decoding="async"></span>
      <span class="yl-brand__name">银临茶舍</span>
    </a>
    <nav class="yl-nav" aria-label="主导航">
      <a class="yl-nav__link" href="guide/">使用指南</a>
      <a class="yl-nav__link" href="recruitment/">茶舍招新</a>
      <a class="yl-nav__link" href="https://github.com/rachel-ylcs/ylcs-kmp" target="_blank" rel="noopener noreferrer">GitHub<span class="yl-nav__arrow" aria-hidden="true">↗</span></a>
    </nav>
  </header>

  <main class="yl-main" id="yl-main" tabindex="-1" data-layout="hero" data-len="3">
    <p class="yl-kicker" id="yl-kicker"><b>00</b><i>/</i><em>碧溪水</em></p>
    <h1 class="yl-title" id="yl-title">碧溪水<span class="yl-title__dot yl-title__dot--accent">。</span></h1>
    <div class="yl-caption" id="yl-caption">
      <p class="yl-caption__line" id="yl-caption-line">晚安，好梦。</p>
      <p class="yl-caption__note" id="yl-caption-note">名姓化入碧溪水 · 留与春风辨认</p>
    </div>
    <div class="yl-actions" id="yl-actions">
      <div class="yl-download">
        <button class="yl-btn" type="button" data-open-download aria-haspopup="dialog" aria-controls="yl-download" aria-expanded="false">
          <span>下载 APP</span>
          <svg viewBox="0 0 16 16" aria-hidden="true" focusable="false"><path d="M8 2.8v8.1M4.8 7.6 8 10.8l3.2-3.2M3.2 13.4h9.6" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>
        </button>
        <span class="yl-version" title="当前版本"><i aria-hidden="true"></i>版本 v{{rachel_version}}</span>
      </div>
      <a class="yl-link" href="https://web.yinlin.love" target="_blank" rel="noopener noreferrer">网页版<span class="yl-link__arrow" aria-hidden="true">↗</span></a>
      <a class="yl-link yl-actions__guide" href="guide/">使用指南<span class="yl-link__arrow yl-link__arrow--line" aria-hidden="true">→</span></a>
    </div>
    <p class="yl-sr">背景是六首银临歌曲的 3D 场景。场景会自动运镜，并随机播放各席动效。使用右侧灯珠、滚轮、数字键 1 至 6 或 PageUp 和 PageDown 换席。数字键 0 返回首页。切换后页面标题会随场景更新。</p>
    <noscript>
      <div class="yl-noscript">
        <p>未启用 JavaScript，直接下载 v{{rachel_version}}</p>
        <ul>
          <li><a href="https://yinlin.love/app/[Android]银临茶舍{{rachel_version}}.apk" download>Android</a></li>
          <li><a href="https://yinlin.love/app/[iOS]银临茶舍{{rachel_version}}.ipa" download>iOS</a></li>
          <li><a href="https://yinlin.love/app/[HarmonyOS]银临茶舍{{rachel_version}}.hap" download>HarmonyOS</a></li>
          <li><a href="https://yinlin.love/app/[Windows]银临茶舍{{rachel_version}}.zip" download>Windows</a></li>
          <li><a href="https://yinlin.love/app/[Linux]银临茶舍{{rachel_version}}.zip" download>Linux</a></li>
          <li><a href="https://yinlin.love/app/[macOS]银临茶舍{{rachel_version}}.zip" download>macOS</a></li>
          <li><a href="https://web.yinlin.love" target="_blank" rel="noopener noreferrer">网页版</a></li>
          <li><a href="https://github.com/rachel-ylcs/ylcs-kmp" target="_blank" rel="noopener noreferrer">服务端</a></li>
        </ul>
      </div>
    </noscript>
  </main>

  <nav class="yl-chapters" id="yl-chapters" aria-label="六席歌单">
    <div class="yl-chapters__list">
      <svg class="yl-chapters__rail" viewBox="0 0 64 356" preserveAspectRatio="none" aria-hidden="true" focusable="false"><path d="M36 22 Q 1 177 36 332" fill="none" stroke="currentColor" stroke-width="1"/></svg>
      <button type="button" class="yl-chapter is-active" data-world="0" style="--i:0;--x:36px" aria-label="第一席：碧溪水（首页）" aria-current="true"><span class="yl-chapter__tag"><i>00</i><b>碧溪水</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="1" style="--i:1;--x:25px" aria-label="第二席：琉璃"><span class="yl-chapter__tag"><i>01</i><b>琉璃</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="2" style="--i:2;--x:19px" aria-label="第三席：你奔向春野"><span class="yl-chapter__tag"><i>02</i><b>你奔向春野</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="3" style="--i:3;--x:19px" aria-label="第四席：腐草为萤"><span class="yl-chapter__tag"><i>03</i><b>腐草为萤</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="4" style="--i:4;--x:25px" aria-label="第五席：无题雪"><span class="yl-chapter__tag"><i>04</i><b>无题雪</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="5" style="--i:5;--x:36px" aria-label="第六席：不老梦"><span class="yl-chapter__tag"><i>05</i><b>不老梦</b></span><span class="yl-chapter__bead"></span></button>
    </div>
  </nav>

  <footer class="yl-foot" id="yl-foot">
    <div class="yl-foot__inner">
      <div class="yl-foot__links" id="yl-foot-links">
        <nav class="yl-foot__group" aria-label="社区">
          <h2>社区</h2>
          <div class="yl-foot__row">
            <a href="https://qm.qq.com/q/8sfRdA1XPy" target="_blank" rel="noopener noreferrer">QQ 水群</a>
            <a href="https://weibo.com/u/7969517430" target="_blank" rel="noopener noreferrer">微博</a>
            <a href="https://space.bilibili.com/3546773870086322" target="_blank" rel="noopener noreferrer">哔哩哔哩</a>
          </div>
        </nav>
        <nav class="yl-foot__group" aria-label="生态">
          <h2>生态</h2>
          <div class="yl-foot__row">
            <a href="https://rachel-ylcs.github.io/ylcs-kmp/" target="_blank" rel="noopener noreferrer">Rachel 框架<span aria-hidden="true"> ↗</span></a>
            <a href="https://web.yinlin.love" target="_blank" rel="noopener noreferrer">Web 版应用<span aria-hidden="true"> ↗</span></a>
            <a href="https://github.com/rachel-ylcs/ylcs-kmp" target="_blank" rel="noopener noreferrer">GitHub 开源仓库<span aria-hidden="true"> ↗</span></a>
          </div>
        </nav>
      </div>
      <div class="yl-foot__legal">
        <span>© 2024-2027 银临茶舍 版权所有</span>
        <span><a href="https://beian.miit.gov.cn" target="_blank" rel="noopener noreferrer">皖ICP备2024063749号</a></span>
      </div>
    </div>
  </footer>
</div>

<dialog class="yl-dialog" id="yl-download" aria-labelledby="yl-download-title">
  <div class="yl-dialog__inner">
    <header class="yl-dialog__head">
      <div>
        <p class="yl-dialog__eyebrow">v{{rachel_version}} · 8 平台 · 全部稳定</p>
        <h2 class="yl-dialog__title" id="yl-download-title" tabindex="-1">选个设备</h2>
      </div>
      <button class="yl-dialog__close" type="button" data-close-download aria-label="关闭">
        <svg viewBox="0 0 20 20" aria-hidden="true" focusable="false"><path d="m5 5 10 10M15 5 5 15" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>
      </button>
    </header>

    <ul class="yl-platforms">
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[Android]银临茶舍{{rachel_version}}.apk" download>
          <span class="yl-pf__code" aria-hidden="true">AND</span>
          <span class="yl-pf__meta"><strong>Android</strong><small>APK · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[iOS]银临茶舍{{rachel_version}}.ipa" download>
          <span class="yl-pf__code" aria-hidden="true">IOS</span>
          <span class="yl-pf__meta"><strong>iOS</strong><small>IPA · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[HarmonyOS]银临茶舍{{rachel_version}}.hap" download>
          <span class="yl-pf__code" aria-hidden="true">HMY</span>
          <span class="yl-pf__meta"><strong>HarmonyOS</strong><small>HAP · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[Windows]银临茶舍{{rachel_version}}.zip" download>
          <span class="yl-pf__code" aria-hidden="true">WIN</span>
          <span class="yl-pf__meta"><strong>Windows</strong><small>ZIP · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[Linux]银临茶舍{{rachel_version}}.zip" download>
          <span class="yl-pf__code" aria-hidden="true">LNX</span>
          <span class="yl-pf__meta"><strong>Linux</strong><small>ZIP · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://yinlin.love/app/[macOS]银临茶舍{{rachel_version}}.zip" download>
          <span class="yl-pf__code" aria-hidden="true">MAC</span>
          <span class="yl-pf__meta"><strong>macOS</strong><small>ZIP · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↓</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://web.yinlin.love" target="_blank" rel="noopener noreferrer">
          <span class="yl-pf__code" aria-hidden="true">WEB</span>
          <span class="yl-pf__meta"><strong>网页版</strong><small>浏览器打开 · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↗</span>
        </a>
      </li>
      <li>
        <a class="yl-pf" href="https://github.com/rachel-ylcs/ylcs-kmp" target="_blank" rel="noopener noreferrer">
          <span class="yl-pf__code" aria-hidden="true">SRV</span>
          <span class="yl-pf__meta"><strong>服务端</strong><small>GitHub 仓库 · 稳定</small></span>
          <span class="yl-pf__go" aria-hidden="true">↗</span>
        </a>
      </li>
    </ul>

    <footer class="yl-dialog__foot">
      <a href="guide/#start">安装与更新说明 <span aria-hidden="true">→</span></a>
      <span>v{{rachel_version}}</span>
    </footer>
  </div>
</dialog>
