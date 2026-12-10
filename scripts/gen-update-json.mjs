#!/usr/bin/env node
/**
 * 生成官网用的 update.json（应用内「检查更新」优先读它）。
 *
 * 数据来源是 GitHub Release 的 assets，但**下载地址默认指向官网自己**
 * （{site}/releases/<文件名>），由 scripts/fetch-release-assets.mjs 把安装包
 * 同步进 site/releases/ 一起部署；GitHub 直链放在 `mirror` 里作为备用。
 *
 * 用法：
 *   node scripts/gen-update-json.mjs --tag v1.5.6 --repo geekrainy/glhub \
 *        --out site/update.json [--base https://glhub.geekrainy.com/] [--github-url]
 *
 * `--github-url`：下载地址改用 GitHub 直链（官网不托管安装包时的退路）。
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
const useGithub = process.argv.includes('--github-url');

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
    // 官网上的文件与 GitHub 附件同名，部署时放在 releases/ 目录下
    assets.push({
      name: a.name,
      url: useGithub ? a.browser_download_url : base + 'releases/' + a.name,
      size: a.size || 0,
      // 备用地址：官网文件缺失时可切换到这里
      mirror: a.browser_download_url,
    });
  }
  assets.sort((x, y) => x.name.localeCompare(y.name));

  if (assets.length === 0) {
    console.error('没有拿到任何 APK 附件，拒绝写出一份空清单');
    process.exit(1);
  }

  const data = {
    version: tag,
    tag: 'v' + tag,
    name: release?.name || 'glhub v' + tag,
    body: release?.body || readChangelog(tag),
    published_at: release?.published_at || new Date().toISOString(),
    // 官网首页，页面里的「GitHub 备用下载」另取 release_url
    page: base,
    release_url: `https://github.com/${repo}/releases/tag/v${tag}`,
    assets,
  };

  writeFileSync(out, JSON.stringify(data, null, 2) + '\n', 'utf8');
  console.log(
    `已写入 ${out}：v${tag}，${assets.length} 个安装包（${useGithub ? 'GitHub 直链' : '官网地址'}）`,
  );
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
