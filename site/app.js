/**
 * 下载区数据来自 update.json（发布时由 scripts/gen-update-json.mjs 生成）。
 * 页面在没有 JS 时也能用：链接指向 releases/ 目录下的固定文件名，由发布脚本同步过去。
 */
(function () {
  'use strict';

  const FALLBACK_VERSION = '1.5.10';
  const ABIS = ['arm64-v8a', 'armeabi-v7a', 'x86_64', 'x86', 'universal'];

  const $ = (id) => document.getElementById(id);

  function fmtSize(bytes) {
    if (!bytes || bytes <= 0) return '';
    const mb = bytes / 1024 / 1024;
    return mb >= 1 ? mb.toFixed(1) + ' MB' : Math.round(bytes / 1024) + ' KB';
  }

  function fmtDate(iso) {
    if (!iso) return '';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return '';
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} 发布`;
  }

  /**
   * 按架构名精确取包。
   * 不能直接用 includes('x86')——x86_64 的文件名里也含 "x86"，会串行。
   * 文件名形如 glhub-1.5.3-x86_64.apk，架构段在末尾。
   */
  function findAsset(assets, abi) {
    const re = new RegExp('-' + abi.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\.apk$', 'i');
    return assets.find((a) => re.test(a.name)) || null;
  }

  /**
   * 主按钮选哪个包：一律优先 arm64-v8a。
   *
   * 之前会按 UA 判断桌面端优先 x86_64，但官网链接经常在电脑上打开、再分享到手机，
   * 那样下到的是模拟器用的包，手机上装不上。现在的手机几乎全是 arm64，
   * 所以固定按 arm64 → armeabi-v7a → universal 的顺序取，x86 只留在表格里供手动选择。
   */
  function detectPreferred(assets) {
    for (const abi of ['arm64-v8a', 'armeabi-v7a']) {
      const hit = findAsset(assets, abi);
      if (hit) return hit;
    }
    return findAsset(assets, 'universal') || assets[0];
  }

  /**
   * 下载二维码：指向主按钮同一个包，随版本自动变化。
   * 用 qrcode-generator 在本地画 SVG，不依赖任何二维码图片服务（也就不会因为外链挂掉而空一块）。
   */
  function renderQr(asset, version) {
    const card = $('qr-card');
    const box = $('qr-code');
    const note = $('qr-note');
    if (!card || !box || !note) return;
    if (!asset || !asset.url || typeof qrcode !== 'function') {
      card.hidden = true;
      return;
    }
    try {
      const qr = qrcode(0, 'M');
      qr.addData(asset.url);
      qr.make();
      box.innerHTML = qr.createSvgTag({ cellSize: 4, margin: 0, scalable: true });
      // 架构名里有连字符（arm64-v8a），不能靠 \w 截，按已知架构逐个精确匹配
      const abi = ABIS.find((a) => findAsset([asset], a)) || '通用包';
      const size = fmtSize(asset.size);
      note.textContent = 'v' + version + ' · ' + abi + (size ? ' · ' + size : '');
      card.hidden = false;
    } catch (e) {
      card.hidden = true;
    }
  }

  function render(data) {
    const version = data.version || FALLBACK_VERSION;
    const assets = (data.assets || []).filter((a) => a && a.name && a.url);

    for (const id of ['dl-version', 'hero-version']) {
      const el = $(id);
      if (!el) continue;
      el.textContent = id === 'hero-version' ? '当前版本 ' + version : version;
    }

    const dateEl = $('dl-date');
    if (dateEl) dateEl.textContent = fmtDate(data.published_at);

    // GitHub 备用下载：指向这一版的 Release 页面，主下载始终走本站
    const gh = $('dl-github');
    if (gh && data.release_url) gh.href = data.release_url;

    // 主按钮：直接下当前设备最合适的包
    const preferred = detectPreferred(assets);
    const primary = $('dl-primary');
    if (primary && preferred) {
      primary.href = preferred.url;
      primary.textContent = '下载 APK · ' + fmtSize(preferred.size);
      primary.setAttribute('download', '');
    }

    renderQr(preferred, version);

    const noteEl = $('notes');
    if (noteEl) noteEl.textContent = data.body || '本次发布没有单独的更新说明。';

    // 表格：填充真实链接与体积，顺序固定，避免每次发布行顺序乱跳
    const tbody = $('dl-table');
    if (!tbody) return;
    for (const a of tbody.querySelectorAll('a[data-asset]')) {
      const abi = a.getAttribute('data-asset');
      const hit = findAsset(assets, abi);
      if (!hit) {
        a.removeAttribute('href');
        a.textContent = abi + '（本版未提供）';
        continue;
      }
      a.href = hit.url;
      a.textContent = hit.name;
      a.setAttribute('download', '');
      const size = fmtSize(hit.size);
      if (size) {
        const td = a.parentElement;
        if (td && !td.querySelector('.size')) {
          const span = document.createElement('span');
          span.className = 'size';
          span.textContent = size;
          td.appendChild(span);
        }
      }
      // 备用地址放 title，鼠标悬停能看到 GitHub 直链
      if (hit.mirror) a.title = '备用地址：' + hit.mirror;
    }
  }

  function load() {
    fetch('update.json', { cache: 'no-cache' })
      .then((r) => (r.ok ? r.json() : Promise.reject(new Error('HTTP ' + r.status))))
      .then(render)
      .catch(() => {
        // 拿不到清单就退回静态链接，至少保证能下载
        for (const abi of ABIS) {
          const a = document.querySelector('a[data-asset="' + abi + '"]');
          if (a) a.href = 'releases/glhub-' + abi + '.apk';
        }
      });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', load);
  } else {
    load();
  }
})();

// 保留无脚本时的原始图片，支持键盘打开和 Esc 关闭。
const preview = document.querySelector('#preview');
if (preview && typeof preview.showModal === 'function') {
  const full = preview.querySelector('img');
  for (const image of document.querySelectorAll('.shots img, .hero-shot img')) {
    const trigger = document.createElement('button');
    trigger.type = 'button';
    trigger.className = 'open-shot';
    trigger.setAttribute('aria-label', '放大查看' + image.alt);
    image.replaceWith(trigger);
    trigger.append(image);
    trigger.addEventListener('click', () => {
      full.src = image.src;
      full.alt = image.alt;
      preview.showModal();
    });
  }
  preview.addEventListener('click', (event) => {
    if (event.target !== full) preview.close();
  });
}
