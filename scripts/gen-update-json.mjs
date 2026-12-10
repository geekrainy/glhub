#!/usr/bin/env node
/**
 * 生成官网用的 update.json（应用内「检查更新」默认读它）。
 *
 * 在发布 job 里运行：从 GitHub Release 的 assets 拿到当前版本所有安装包的
 * 真实下载地址与体积，写成官网的清单。
 *
 * 下载地址有两种模式：
 *  - 默认：直连 GitHub 的附件下载地址（官网只保证「更新清单」可访问）；
 *  - `--site-download`：改成 {site}/releases/<文件名>，配合 sync-site-releases.mjs
 *    把安装包也同步到官网，国内用户下载完全不走 GitHub。注意 Cloudflare Pages
 *    单文件上限 25 MiB。
 *
 * 用法：
 *   node scripts/gen-update-json.mjs --tag v1.5.3 --repo geekrainy/glhub \
 *        --out site/update.json [--base https://glhub.geekrainy.com/] [--site-download]
 *
 * 只依赖 Node 内置能力，不装任何包。
 */
import {readFileSync, writeFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {dirname, resolve} from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..');

function arg(name, fallback = '') {
  const i = process.argv.indexOf('--' + name);
  if (i === -1) return fallback;
  const v = process.argv[i + 1];
  return v && !v.startsWith('--') ? v : fallback;
}

const tag = arg('tag').replace(/^v/, '');
const repo = arg('repo', 'geekrainy/glhub');
const base = arg('base', 'https://glhub.geekrainy.com/').replace(/\/?$/, '/');
const out = resolve(root, arg('out', 'site/update.json'));
const siteDownload = process.argv.includes('--site-download');

if (!tag) {
  console.error('缺少 --tag');
  process.exit(1);
}

const token = process.env.GITHUB_TOKEN || process.env.GH_TOKEN || '';
const headers = {
  'Accept': 'application/vnd.github+json',
  'User-Agent': 'glhub-site-generator',
  ...(token ? {Authorization: `Bearer ${token}`} : {}),
};

async function main() {
  // 优先用 tag 精确拿这一版；接口失败时退回 CHANGELOG 里的一段说明
  let release = null;
  try {
    const res = await fetch(`https://api.github.com/repos/${repo}/releases/tags/v${tag}`, {headers});
    if (res.ok) release = await res.json();
    else console.warn(`Release 接口返回 ${res.status}，改用本地信息`);
  } catch (e) {
    console.warn('Release 接口不可用：' + e.message);
  }

  const assets = [];
  for (const a of release?.assets || []) {
    if (!/\.apk$/i.test(a.name)) continue;
    // 站内直下时文件名与 GitHub 一致，发布脚本已同步到 releases/；
    // 否则直接用 GitHub 的附件下载地址
    assets.push({
      name: a.name,
      url: siteDownload ? base + 'releases/' + a.name : a.browser_download_url,
      size: a.size || 0,
      // 备用地址：站内文件缺失时还能直连 GitHub
      mirror: a.browser_download_url,
    });
  }
  assets.sort((x, y) => x.name.localeCompare(y.name));

  const body = release?.body || readChangelog(tag);

  const data = {
    version: tag,
    tag: 'v' + tag,
    name: release?.name || 'glhub v' + tag,
    body,
    published_at: release?.published_at || new Date().toISOString(),
    page: base,
    release_url: `https://github.com/${repo}/releases/tag/v${tag}`,
    assets,
  };

  if (assets.length === 0) {
    console.error('没有拿到任何 APK 附件，拒绝写出一份空清单');
    process.exit(1);
  }

  writeFileSync(out, JSON.stringify(data, null, 2) + '\n', 'utf8');
  console.log(`已写入 ${out}：v${tag}，${assets.length} 个安装包`);
}

/** 接口不可用时，从 CHANGELOG 里取当前版本那一节 */
function readChangelog(version) {
  try {
    const md = readFileSync(resolve(root, 'CHANGELOG.md'), 'utf8').split('\n');
    const out = [];
    let inside = false;
    for (const line of md) {
      if (/^## /.test(line)) {
        if (inside) break;
        inside = new RegExp(`^##\\s+${version.replace(/\./g, '\\.')}([\\s　—-]|$)`).test(line);
      }
      if (inside) out.push(line);
    }
    return out.join('\n').trim();
  } catch {
    return '';
  }
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
