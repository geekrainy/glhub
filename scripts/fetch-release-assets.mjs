#!/usr/bin/env node
/**
 * 把某个 Release 的安装包同步进 site/releases/，随站点一起部署。
 *
 * 站点直接提供安装包下载，国内用户不必走 GitHub；GitHub 只作为备用地址。
 * 只保留「当前这一版」的文件：换版本时清掉旧包，避免站点体积越滚越大
 * （Cloudflare Workers 静态资源有总量限制，几个版本的 APK 很容易撞上）。
 *
 * 用法：
 *   node scripts/fetch-release-assets.mjs --tag v1.5.6 --repo geekrainy/glhub \
 *        --dir site/releases
 *
 * 走 GitHub Actions 时带 GITHUB_TOKEN，避免匿名下载被限流。
 */
import {createWriteStream, mkdirSync, existsSync, readdirSync, rmSync, statSync} from 'node:fs';
import {Readable} from 'node:stream';
import {pipeline} from 'node:stream/promises';
import {basename, resolve} from 'node:path';

function arg(name, fallback = '') {
  const i = process.argv.indexOf('--' + name);
  if (i === -1) return fallback;
  const v = process.argv[i + 1];
  return v && !v.startsWith('--') ? v : fallback;
}

const tag = arg('tag').replace(/^v/, '');
const repo = arg('repo', 'geekrainy/glhub');
const dir = resolve(arg('dir', 'site/releases'));

if (!tag) {
  console.error('缺少 --tag');
  process.exit(1);
}

const token = process.env.GITHUB_TOKEN || process.env.GH_TOKEN || '';
const headers = {
  'Accept': 'application/vnd.github+json',
  'User-Agent': 'glhub-site-sync',
  ...(token ? {Authorization: `Bearer ${token}`} : {}),
};

/** 只同步安装包与校验清单 */
const KEEP = /\.apk$/i;

async function main() {
  const res = await fetch(`https://api.github.com/repos/${repo}/releases/tags/v${tag}`, {headers});
  if (!res.ok) throw new Error(`Release 接口返回 ${res.status}`);
  const release = await res.json();

  const wanted = (release.assets || []).filter(
    (a) => KEEP.test(a.name) || a.name === 'SHA256SUMS.txt',
  );
  if (wanted.length === 0) throw new Error('这个 Release 里没有安装包');

  // 换版本时先清空：站点只保留当前版本，旧包不再可用
  if (existsSync(dir)) {
    const stale = readdirSync(dir).filter((f) => !wanted.some((w) => w.name === f));
    for (const f of stale) {
      rmSync(resolve(dir, f));
      console.log(`清理旧文件 ${f}`);
    }
  }
  mkdirSync(dir, {recursive: true});

  let total = 0;
  for (const asset of wanted) {
    const target = resolve(dir, basename(asset.name));
    if (existsSync(target) && statSync(target).size === asset.size) {
      total += asset.size;
      console.log(`跳过（已存在）${asset.name}`);
      continue;
    }
    // 用 API 地址下载（带 token），不经过 HTML 跳转
    const dl = await fetch(asset.url, {
      headers: {...headers, 'Accept': 'application/octet-stream'},
      redirect: 'follow',
    });
    if (!dl.ok) throw new Error(`${asset.name} 下载失败：HTTP ${dl.status}`);
    await pipeline(Readable.fromWeb(dl.body), createWriteStream(target));
    const size = statSync(target).size;
    total += size;
    console.log(`已同步 ${asset.name}（${(size / 1024 / 1024).toFixed(1)} MB）`);
  }
  console.log(`合计 ${(total / 1024 / 1024).toFixed(1)} MB → ${dir}`);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
