/**
 * 下载区数据来自 update.json（发布时由 scripts/gen-update-json.mjs 生成）。
 * 页面在没有 JS 时也能用：链接指向 releases/ 目录下的固定文件名，由发布脚本同步过去。
 */
(function () {
  'use strict';

  const FALLBACK_VERSION = '1.5.5';
  const ABIS = ['arm64-v8a', 'armeabi-v7a', 'x86_64', 'x86', 'universal'];
  // ARM 手机的优先级；PC/模拟器优先 x86_64
  const ARM_ORDER = ['arm64-v8a', 'armeabi-v7a'];
  const X86_ORDER = ['x86_64', 'x86'];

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

  function detectPreferred(assets) {
    const ua = navigator.userAgent || '';
    const isX86 = /x86|Windows NT|Intel Mac/i.test(ua) && !/Android/i.test(ua);
    const order = isX86 ? X86_ORDER.concat(ARM_ORDER) : ARM_ORDER.concat(X86_ORDER);
    for (const abi of order) {
      const hit = findAsset(assets, abi);
      if (hit) return hit;
    }
    return findAsset(assets, 'universal') || assets[0];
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

    // 主按钮：直接下当前设备最合适的包
    const preferred = detectPreferred(assets);
    const primary = $('dl-primary');
    if (primary && preferred) {
      primary.href = preferred.url;
      primary.textContent = '下载 APK · ' + fmtSize(preferred.size);
      primary.setAttribute('download', '');
    }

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
      if (size && a.parentElement) a.parentElement.title = size;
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
