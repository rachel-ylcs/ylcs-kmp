---
title: 银临茶舍
description: 晚安，好梦。银临茶舍：听歌，看现场，和同好坐到散场。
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
      <a class="yl-nav__link" href="guide/"><span class="yl-label--full">使用指南</span><span class="yl-label--portrait">指南</span></a>
      <a class="yl-nav__link" href="recruitment/"><span class="yl-label--full">茶舍招新</span><span class="yl-label--portrait">招新</span></a>
      <a class="yl-nav__link" href="https://github.com/rachel-ylcs/ylcs-kmp" target="_blank" rel="noopener noreferrer"><span class="yl-label--full">GitHub</span><span class="yl-label--portrait">Github</span><span class="yl-nav__arrow" aria-hidden="true">↗</span></a>
    </nav>
  </header>

  <main class="yl-main" id="yl-main" tabindex="-1">
    <div class="yl-heading">
      <p class="yl-kicker" id="yl-kicker"><b>01</b><i>/</i><em>粼粼</em></p>
      <h1 class="yl-title"><span id="yl-title">碧溪水</span><span class="yl-title__dot">。</span></h1>
    </div>
    <div class="yl-content">
      <div class="yl-actions" id="yl-actions" data-chapter="bixi">
        <button class="yl-btn yl-download" type="button" data-open-download aria-haspopup="dialog" aria-controls="yl-download" aria-expanded="false">
          <span class="yl-download__label">
            <span>下载 APP</span>
            <svg viewBox="0 0 16 16" aria-hidden="true" focusable="false"><path d="M8 2.8v8.1M4.8 7.6 8 10.8l3.2-3.2M3.2 13.4h9.6" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/></svg>
          </span>
          <span class="yl-version"><i aria-hidden="true"></i>版本 v{{rachel_version}}</span>
        </button>
        <a class="yl-link" href="https://web.yinlin.love" target="_blank" rel="noopener noreferrer">网页版<span class="yl-link__arrow" aria-hidden="true">↗</span></a>
        <a class="yl-link" href="guide/"><span class="yl-label--full">使用指南</span><span class="yl-label--portrait">指南</span><span class="yl-link__arrow yl-link__arrow--line" aria-hidden="true">→</span></a>
      </div>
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
      <section class="yl-feature" data-chapter="liuli" aria-labelledby="yl-album-title" hidden>
        <h2 class="yl-feature__title yl-album-title" id="yl-album-title"><strong>1500+</strong> <span>4K 演出与写真美图</span></h2>
        <div class="yl-photo-albums">
          <figure>
            <div class="yl-photo-albums__pair">
              <img src="assets/media/liuli-album/concert-stage.webp" alt="山色有无中演唱会上的红色舞台" loading="lazy" decoding="async">
              <img src="assets/media/liuli-album/concert-audience.webp" alt="山色有无中演唱会的舞台与全场合影" loading="lazy" decoding="async">
            </div>
            <figcaption>个人演唱会</figcaption>
          </figure>
          <figure>
            <div class="yl-photo-albums__pair">
              <img src="assets/media/liuli-album/festival-stage.webp" alt="南京国风天华音乐节的蓝色舞台" loading="lazy" decoding="async">
              <img src="assets/media/liuli-album/festival-portrait.webp" alt="八一七稻米节的持花写真" loading="lazy" decoding="async">
            </div>
            <figcaption>音乐节</figcaption>
          </figure>
          <figure>
            <div class="yl-photo-albums__pair">
              <img src="assets/media/liuli-album/portrait-forest.webp" alt="端午主题的林间写真" loading="lazy" decoding="async">
              <img src="assets/media/liuli-album/portrait-studio.webp" alt="VINTAGE 复古杂志写真" loading="lazy" decoding="async">
            </div>
            <figcaption>写真</figcaption>
          </figure>
          <figure>
            <div class="yl-photo-albums__pair">
              <img src="assets/media/liuli-album/collab-street.webp" alt="重庆街头的 T3 出行联名照片" loading="lazy" decoding="async">
              <img src="assets/media/liuli-album/collab-portrait.webp" alt="格物论道活动的银临侧面照" loading="lazy" decoding="async">
            </div>
            <figcaption>联名</figcaption>
          </figure>
        </div>
      </section>
      <section class="yl-feature" data-chapter="chunye" aria-labelledby="yl-feed-title" hidden>
        <h2 class="yl-feature__title" id="yl-feed-title">银临资讯与演出活动</h2>
        <div class="yl-square-grid">
          <figure class="yl-example yl-calendar">
            <figcaption><strong id="yl-calendar-title">演出日历</strong><time id="yl-calendar-month" data-calendar-month></time></figcaption>
            <table aria-labelledby="yl-calendar-title yl-calendar-month">
              <thead><tr><th scope="col">一</th><th scope="col">二</th><th scope="col">三</th><th scope="col">四</th><th scope="col">五</th><th scope="col">六</th><th scope="col">日</th></tr></thead>
              <tbody data-calendar-days></tbody>
            </table>
          </figure>
          <div class="yl-example yl-feed-sources">
            <strong>平台信息流</strong>
            <ul class="yl-platform-feed">
              <li><img src="assets/media/platforms/weibo.svg" alt="" width="20" height="20">微博</li>
              <li><img src="assets/media/platforms/chaohua.svg" alt="" width="20" height="20">超话</li>
              <li><img src="assets/media/platforms/bilibili.svg" alt="" width="20" height="20">B 站</li>
              <li><img src="assets/media/platforms/douyin.svg" alt="" width="20" height="20">抖音</li>
              <li><img src="assets/media/platforms/redbook.svg" alt="" width="20" height="20">小红书</li>
            </ul>
            <p>实时同步银临的五平台动态</p>
          </div>
        </div>
      </section>
      <section class="yl-feature" data-chapter="fuying" aria-labelledby="yl-community-title" hidden>
        <h2 class="yl-feature__title" id="yl-community-title">分享与热爱共鸣</h2>
        <div class="yl-square-grid">
          <div class="yl-example yl-forum-example" aria-label="社区主题帖示意">
            <strong>社区主题帖</strong>
            <div class="yl-forum-example__posts">
              <div>
                <article>
                  <img src="assets/media/fuying-posts/live.webp" alt="银临在红色灯光下演出" width="362" height="440" loading="lazy" decoding="async">
                  <div><strong>红色舞台</strong><span>演出现场</span></div>
                </article>
                <article>
                  <img src="assets/media/fuying-posts/spring.webp" alt="银临的林间端午写真" width="293" height="440" loading="lazy" decoding="async">
                  <div><strong>端午写真</strong><span>写真分享</span></div>
                </article>
              </div>
              <div>
                <article>
                  <img src="assets/media/fuying-posts/festival.webp" alt="银临在南京国风天华音乐节的蓝色舞台" width="293" height="440" loading="lazy" decoding="async">
                  <div><strong>国风天华现场</strong><span>舞台回顾</span></div>
                </article>
                <article>
                  <img src="assets/media/fuying-posts/street.webp" alt="银临在重庆街头的联名照片" width="440" height="293" loading="lazy" decoding="async">
                  <div><strong>山城街拍</strong><span>联名活动</span></div>
                </article>
              </div>
            </div>
          </div>
          <div class="yl-example yl-footprints" aria-label="演出足迹与现场歌曲统计示意">
            <figure class="yl-concert-example">
              <img src="assets/media/fuying-concert.webp" alt="银临《山色有无中》北京收官场演出现场" width="640" height="427" loading="lazy" decoding="async">
              <figcaption class="yl-concert-example__record"><strong>点亮现场</strong><span>✦ 已点亮</span></figcaption>
            </figure>
            <figure class="yl-song-example">
              <figcaption class="yl-song-example__header"><strong>听过的歌</strong><small>场次示例</small></figcaption>
              <ul class="yl-song-example__chart">
                <li style="--count: 4"><span>碧溪水</span><i aria-hidden="true"></i><b>4</b></li>
                <li style="--count: 3"><span>琉璃</span><i aria-hidden="true"></i><b>3</b></li>
                <li style="--count: 2"><span>无题雪</span><i aria-hidden="true"></i><b>2</b></li>
              </ul>
            </figure>
          </div>
        </div>
      </section>
      <section class="yl-feature" data-chapter="wutixue" aria-labelledby="yl-player-title" hidden>
        <div class="yl-feature-heading">
          <h2 class="yl-feature__title" id="yl-player-title">内置播放器</h2>
          <span class="yl-player-library"><strong>200+</strong> 银临歌曲</span>
          <div class="yl-player-labels"><span>无损音质</span><span>平台导入</span></div>
        </div>
        <figure class="yl-player-preview" aria-label="无损播放器界面示意">
          <div class="yl-player-preview__deck">
            <img class="yl-player-preview__cover" src="assets/media/wutixue-cover.webp" alt="蓝色水面上的月影" width="480" height="480" loading="lazy" decoding="async">
            <div class="yl-player-preview__body">
              <div class="yl-player-preview__track"><strong>无题雪</strong><span>银临 · 风花雪月</span></div>
              <div class="yl-player-preview__timeline" aria-hidden="true"><i></i><span>01:28</span><span>04:14</span></div>
              <div class="yl-player-preview__transport" aria-hidden="true">
                <svg viewBox="0 0 20 20"><path d="M5 5v10m10-10L8 10l7 5z"/></svg>
                <span><svg viewBox="0 0 20 20"><path d="M7 5v10m6-10v10"/></svg></span>
                <svg viewBox="0 0 20 20"><path d="M15 5v10M5 5l7 5-7 5z"/></svg>
              </div>
            </div>
          </div>
          <figcaption class="yl-player-preview__lyrics" aria-label="歌词示意">
            <p>我的心上人明雪澄岚</p>
            <p aria-current="true">春江送月鉴眉岸</p>
            <p>乱世中情义百炼千煅</p>
            <p>未肯半分输慨然</p>
          </figcaption>
        </figure>
        <ul class="yl-player-formats" aria-label="播放器支持">
          <li><svg viewBox="0 0 20 20" aria-hidden="true"><path d="M5 6h10M3 10h10m-8 4h10m2-5v2"/></svg>动态歌词</li>
          <li><svg viewBox="0 0 20 20" aria-hidden="true"><rect x="2.5" y="4.5" width="15" height="11" rx="2"/><path d="m8 7.5 5 2.5L8 12.5z"/></svg>PV 视频</li>
          <li><svg viewBox="0 0 20 20" aria-hidden="true"><path d="M8 14V5l7-1.5v9"/><ellipse cx="5.5" cy="14" rx="2.5" ry="1.7"/><ellipse cx="12.5" cy="12.5" rx="2.5" ry="1.7"/></svg>伴奏</li>
          <li><svg viewBox="0 0 20 20" aria-hidden="true"><rect x="4" y="6" width="11" height="9" rx="1.5"/><path d="M7 4h8.5A1.5 1.5 0 0 1 17 5.5V12M8 9l3 1.5L8 12z"/></svg>动画</li>
        </ul>
      </section>
      <section class="yl-feature" data-chapter="bulaomeng" aria-labelledby="yl-games-title" hidden>
        <h2 class="yl-feature__title" id="yl-games-title">和同好一起玩</h2>
        <div class="yl-example-pair">
          <figure class="yl-example yl-game-example">
            <div class="yl-lyric-illustration">
              <div><strong>猜歌名</strong><small>线索示意</small></div>
              <p>专辑 · 风花雪月</p>
              <div class="yl-lyric-illustration__answer" aria-hidden="true"><span><b>无</b></span><span><b>题</b></span><span><i>？</i><b>雪</b></span><em>答对了</em></div>
            </div>
            <figcaption><strong>歌词小游戏</strong><span>与同好出题、解题</span></figcaption>
          </figure>
          <figure class="yl-example yl-game-example">
            <div class="yl-rhythm-illustration" role="img" aria-label="琴韵节奏轨道和判定线示意">
              <canvas class="yl-rhythm-illustration__canvas" aria-hidden="true"></canvas>
            </div>
            <figcaption><strong>琴韵</strong><span>音游在线体验</span></figcaption>
          </figure>
        </div>
      </section>
    </div>
    <p class="yl-sr">背景是六首银临歌曲的 3D 场景。场景会自动运镜，并随机播放各席动效。使用右侧灯珠、滚轮、数字键 1 至 6 或 PageUp 和 PageDown 换席。数字键 0 返回首页。切换后页面标题会随场景更新。</p>
  </main>

  <nav class="yl-chapters" id="yl-chapters" aria-label="六席歌单">
    <div class="yl-chapters__list">
      <svg class="yl-chapters__rail" viewBox="0 0 64 356" preserveAspectRatio="none" aria-hidden="true" focusable="false"><path d="M36 22 Q 1 177 36 332" fill="none" stroke="currentColor" stroke-width="1.5"/></svg>
      <button type="button" class="yl-chapter is-active" data-world="0" style="--i:0;--x:36px" aria-label="第一席：下载" aria-current="true"><span class="yl-chapter__tag"><i>01</i><b>下载</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="1" style="--i:1;--x:25px" aria-label="第二席：集锦"><span class="yl-chapter__tag"><i>02</i><b>集锦</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="2" style="--i:2;--x:19px" aria-label="第三席：演出"><span class="yl-chapter__tag"><i>03</i><b>演出</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="3" style="--i:3;--x:19px" aria-label="第四席：社区"><span class="yl-chapter__tag"><i>04</i><b>社区</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="4" style="--i:4;--x:25px" aria-label="第五席：听歌"><span class="yl-chapter__tag"><i>05</i><b>听歌</b></span><span class="yl-chapter__bead"></span></button>
      <button type="button" class="yl-chapter" data-world="5" style="--i:5;--x:36px" aria-label="第六席：音游"><span class="yl-chapter__tag"><i>06</i><b>音游</b></span><span class="yl-chapter__bead"></span></button>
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
