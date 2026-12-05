// The moved site (build.mjs --moved, npm run deploy:moved): what the OLD Pages project serves after the link host
// changed (docs/server-setup.md 3.4). A link already sent goes on to the new host with its token, assetlinks.json
// stays for the installed apps, and the page itself is gone. The real wrangler never runs here.
// Run with `npm test` (node --test).

import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { mkdtemp, readFile, readdir, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { after, before, describe, it } from 'node:test';
import { buildMoved, DEPLOY_BRANCH, MOVED_DIR, movedRedirects, pageProjectName, readMovedConfig, summary } from '../build.mjs';

const web = join(dirname(fileURLToPath(import.meta.url)), '..');
const scripts = JSON.parse(await readFile(join(web, 'package.json'), 'utf8')).scripts;
const script = scripts['deploy:moved'];
const steps = script.split(' && ');
const fakeWrangler =
  'wrangler() { printf "WRANGLER metrics=%s" "$WRANGLER_SEND_METRICS"; for a in "$@"; do printf " [%s]" "$a"; done; printf "\\n"; }; ';
const fingerprint = (pair) => Array.from({ length: 32 }, () => pair).join(':');
const ready = {
  MOVED_TO: 'new-links.pages.dev',
  ANDROID_PACKAGE: 'com.someone.split',
  ANDROID_CERT_SHA256: fingerprint('AA'),
};

function sh(text, vars) {
  return spawnSync('/bin/sh', ['-c', fakeWrangler + text], {
    cwd: web,
    env: { PATH: process.env.PATH, HOME: process.env.HOME, ...vars },
    encoding: 'utf8',
  });
}

function buildCli(args, vars) {
  return spawnSync(process.execPath, ['build.mjs', ...args], {
    cwd: web,
    env: { PATH: process.env.PATH, HOME: process.env.HOME, ...vars },
    encoding: 'utf8',
  });
}

let out;
const read = (path) => readFile(join(out, path), 'utf8');

before(async () => {
  out = await mkdtemp(join(tmpdir(), 'xpense-web-moved-'));
  await buildMoved({ outDir: join(out, 'site'), env: ready });
});
after(() => rm(out, { recursive: true, force: true }));

describe('moved site', () => {
  it('sends a link, with its token, and the front page to the new host', async () => {
    assert.equal(await read('site/_redirects'),
      '/pay/*  https://new-links.pages.dev/pay/:splat  302\n' +
      '/pay  https://new-links.pages.dev/pay  302\n' +
      '/  https://new-links.pages.dev/  302\n');
    assert.equal(movedRedirects('a.b.dev'), '/pay/*  https://a.b.dev/pay/:splat  302\n/pay  https://a.b.dev/pay  302\n/  https://a.b.dev/  302\n');
    // Every rule is a redirect to the new host: none rewrites (200), and none catches /.well-known/.
    for (const line of (await read('site/_redirects')).trim().split('\n')) {
      const [from, to, status] = line.split(/\s+/);
      assert.ok(from === '/' || from.startsWith('/pay'), line);
      assert.ok(to.startsWith('https://new-links.pages.dev/'), line);
      assert.equal(status, '302', line);
    }
  });

  it('keeps assetlinks.json, so an installed app that knows the old host still opens its links', async () => {
    const [entry] = JSON.parse(await read('site/.well-known/assetlinks.json'));
    assert.deepEqual(entry.relation, ['delegate_permission/common.handle_all_urls']);
    assert.equal(entry.target.package_name, 'com.someone.split');
    assert.deepEqual(entry.target.sha256_cert_fingerprints, [fingerprint('AA')]);
  });

  it('leaves the page out and keeps the not-found page, with what it draws with', async () => {
    const top = await readdir(join(out, 'site'));
    for (const gone of ['pay.html', 'pay.js', 'config.js', 'index.html', 'icons']) assert.ok(!top.includes(gone), gone);
    for (const kept of ['404.html', 'pay.css', 'tokens.css', 'favicon-32.png', 'fonts', 'robots.txt', '_headers', '_redirects', '.well-known']) {
      assert.ok(top.includes(kept), kept);
    }
    const html = await read('site/404.html');
    assert.ok(html.includes('SumBuddy') && !html.includes('%APP_NAME%'));
    assert.match(html, /<meta name="robots" content="noindex, nofollow">/);
    assert.match(html, /<meta name="referrer" content="no-referrer">/);
    assert.doesNotMatch(html, /<script\b|<style\b|\sstyle=|(src|href)="(https?:)?\/\//i);
    assert.equal(await read('site/robots.txt'), 'User-agent: *\nDisallow: /\n');
  });

  it('keeps the privacy headers and lets the pages call nothing', async () => {
    const headers = await read('site/_headers');
    for (const line of ['X-Robots-Tag: noindex, nofollow', 'Referrer-Policy: no-referrer', 'X-Frame-Options: DENY',
      'X-Content-Type-Options: nosniff']) {
      assert.ok(headers.includes(`  ${line}\n`), line);
    }
    assert.ok(headers.includes("connect-src 'none';"));
    assert.ok(!headers.includes('%API_ORIGIN%') && !/connect-src https?:/.test(headers));
  });

  it('needs MOVED_TO as a host name only, and refuses a placeholder', () => {
    const config = (env, options) => readMovedConfig({ ...ready, ...env }, options);
    assert.equal(config({ MOVED_TO: ' New-Links.Pages.Dev ' }).movedTo, 'new-links.pages.dev');
    assert.equal(config({ MOVED_TO: 'pay.links.example-site.org' }).movedTo, 'pay.links.example-site.org');
    for (const MOVED_TO of [undefined, '', '  ']) {
      assert.throws(() => readMovedConfig({ ...ready, MOVED_TO }), /MOVED_TO is empty/, String(MOVED_TO));
    }
    for (const MOVED_TO of ['https://new-links.pages.dev', 'new-links.pages.dev/', 'new-links.pages.dev/pay', 'new-links',
      'new links.pages.dev', 'new-links.pages.dev:8443', '-new.pages.dev', 'new-.pages.dev', 'new..pages.dev',
      'new-links.pages.dev?x=1', 'a@new-links.pages.dev', '127.0.0.1', 'new-links.pages.dev\n/x  /y  200']) {
      assert.throws(() => config({ MOVED_TO }), /MOVED_TO must be a host name only/, MOVED_TO);
    }
    for (const MOVED_TO of ['links.example.com', 'example.org', 'xpense.app', 'app.localhost', 'links.test', 'x.invalid']) {
      assert.throws(() => config({ MOVED_TO }), /MOVED_TO still holds a placeholder/, MOVED_TO);
    }
  });

  it('needs the app package, as the page does, and checks the fingerprints', () => {
    assert.throws(() => readMovedConfig({ ...ready, ANDROID_PACKAGE: '' }), /ANDROID_PACKAGE is required/);
    assert.throws(() => readMovedConfig({ ...ready, ANDROID_PACKAGE: 'not a package' }), /ANDROID_PACKAGE is not a package name/);
    assert.throws(() => readMovedConfig({ ...ready, ANDROID_CERT_SHA256: 'AB:CD' }), /ANDROID_CERT_SHA256/);
    // No API_BASE is needed, and one that is set is ignored: the moved site calls nothing.
    assert.equal(readMovedConfig({ ...ready, API_BASE: 'http://localhost:8787' }).movedTo, 'new-links.pages.dev');
  });

  it('a build that is not a deploy only warns while the fingerprint is the placeholder', async () => {
    const result = await buildMoved({ outDir: join(out, 'no-certs'), env: { ...ready, ANDROID_CERT_SHA256: '' } });
    assert.ok(result.warnings.some((w) => w.includes('placeholder fingerprint')));
    const [entry] = JSON.parse(await read('no-certs/.well-known/assetlinks.json'));
    assert.deepEqual(entry.target.sha256_cert_fingerprints, ['REPLACE_WITH_RELEASE_SIGNING_CERT_SHA256']);
  });

  it('prints where the links go, and never an API address', () => {
    const config = readMovedConfig({ ...ready, PAGES_PROJECT: 'old-links' }, { deploy: true });
    const text = summary({ outDir: MOVED_DIR, config }).join('\n');
    assert.match(text, /Built dist-moved \(the moved site, for the old project\)/);
    assert.match(text, new RegExp(`Pages project +old-links, branch ${DEPLOY_BRANCH}`));
    assert.match(text, /Links go to +https:\/\/new-links\.pages\.dev\/pay\/<token>/);
    assert.match(text, /package com\.someone\.split/);
    assert.ok(text.includes(fingerprint('AA')));
    assert.doesNotMatch(text, /API_BASE|Get the app|undefined/);
  });
});

describe('npm run deploy:moved', () => {
  it('builds the moved site first, then deploys dist-moved, never dist, to the project on branch main', () => {
    assert.equal(MOVED_DIR, 'dist-moved');
    assert.equal(steps.length, 2, script);
    assert.equal(steps[0], 'node build.mjs --moved --deploy');
    assert.equal(steps[1],
      `WRANGLER_SEND_METRICS=false wrangler pages deploy ${MOVED_DIR} --project-name "$PAGES_PROJECT" --branch ${DEPLOY_BRANCH}`);
    assert.doesNotMatch(script, /--force/);
    // And the page's own deploy never picks up the moved site.
    assert.doesNotMatch(scripts.deploy, /moved/);
  });

  it('stops before wrangler when PAGES_PROJECT or MOVED_TO is missing', () => {
    for (const vars of [{ ...ready }, { ...ready, PAGES_PROJECT: 'old-links.pages.dev' }, { ...ready, PAGES_PROJECT: 'old-links', MOVED_TO: '' },
      { ...ready, PAGES_PROJECT: 'old-links', MOVED_TO: 'https://new-links.pages.dev' }]) {
      const run = sh(script.replace('--moved --deploy', `--moved --deploy --out ${join(out, 'never')}`), vars);
      assert.equal(run.status, 1, JSON.stringify(vars));
      assert.match(run.stderr, /PAGES_PROJECT|MOVED_TO/, JSON.stringify(vars));
      assert.doesNotMatch(run.stdout, /WRANGLER/, JSON.stringify(vars));
    }
    assert.ok(!existsSync(join(out, 'never')), 'nothing built');
  });

  it('refuses to put the moved site on the link host itself: its redirects would never end', () => {
    assert.throws(() => readMovedConfig({ ...ready, PAGES_PROJECT: 'new-links' }, { deploy: true }),
      /MOVED_TO \(new-links\.pages\.dev\) is the host of PAGES_PROJECT itself/);
    const run = buildCli(['--moved', '--deploy', '--out', join(out, 'loop')], { ...ready, PAGES_PROJECT: 'new-links' });
    assert.equal(run.status, 1);
    assert.match(run.stderr, /PAGES_PROJECT must be the old project/);
    assert.ok(!existsSync(join(out, 'loop')), 'nothing built');
  });

  it('refuses the link page\'s own project, whatever MOVED_TO says', () => {
    // The two values swapped (the old host in MOVED_TO), or a link host that is not <name>.pages.dev.
    const page = pageProjectName();
    for (const MOVED_TO of ['old-links.pages.dev', `${page}-x7k2.pages.dev`, 'links.someone.org']) {
      assert.throws(() => readMovedConfig({ ...ready, MOVED_TO, PAGES_PROJECT: page }, { deploy: true }),
        /is the link page's own project|is the host of PAGES_PROJECT itself/, MOVED_TO);
    }
    assert.throws(() => readMovedConfig({ ...ready, PAGES_PROJECT: 'my-page' }, { deploy: true, pageProject: 'my-page' }),
      /PAGES_PROJECT \(my-page\) is the link page's own project/);
    const run = buildCli(['--moved', '--deploy', '--out', join(out, 'own')], { ...ready, MOVED_TO: 'old-links.pages.dev', PAGES_PROJECT: page });
    assert.equal(run.status, 1);
    assert.match(run.stderr, /The moved site goes to the old project only/);
    assert.ok(!existsSync(join(out, 'own')), 'nothing built');
  });

  it('refuses to deploy without a fingerprint: the placeholder would replace the file installed apps check', () => {
    for (const ANDROID_CERT_SHA256 of [undefined, '', ' , ']) {
      const env = { ...ready, PAGES_PROJECT: 'old-links', ANDROID_CERT_SHA256 };
      assert.throws(() => readMovedConfig(env, { deploy: true }), /ANDROID_CERT_SHA256 is empty: npm run deploy:moved/, String(ANDROID_CERT_SHA256));
    }
    const run = sh(script.replace('--moved --deploy', `--moved --deploy --out ${join(out, 'no-cert')}`),
      { ...ready, PAGES_PROJECT: 'old-links', ANDROID_CERT_SHA256: '' });
    assert.equal(run.status, 1);
    assert.match(run.stderr, /ANDROID_CERT_SHA256 is empty/);
    assert.doesNotMatch(run.stdout, /WRANGLER/);
    assert.ok(!existsSync(join(out, 'no-cert')), 'nothing built');
  });

  it('builds for the old project and hands wrangler the folder, the project and branch main', async () => {
    const built = buildCli(['--moved', '--deploy', '--out', join(out, 'cli')], { ...ready, PAGES_PROJECT: 'old-links' });
    assert.equal(built.status, 0, built.stderr);
    assert.match(built.stdout, /Pages project +old-links, branch main/);
    assert.match(built.stdout, /Links go to +https:\/\/new-links\.pages\.dev\/pay\/<token>/);
    assert.equal(built.stderr, '');
    assert.ok((await read('cli/_redirects')).startsWith('/pay/*  https://new-links.pages.dev/pay/:splat  302\n'));
    const run = sh(steps[1], { PAGES_PROJECT: 'old-links' });
    assert.equal(run.status, 0, run.stderr);
    assert.equal(run.stdout,
      'WRANGLER metrics=false [pages] [deploy] [dist-moved] [--project-name] [old-links] [--branch] [main]\n');
  });

  it('a plain build never writes the moved site, and the moved build never writes dist', async () => {
    const page = buildCli(['--out', join(out, 'page')], { API_BASE: 'http://localhost:8787' });
    assert.equal(page.status, 0, page.stderr);
    assert.equal((await read('page/_redirects')).trim(), '/pay/*  /pay  200');
    assert.ok(existsSync(join(out, 'page', 'pay.html')));
  });
});
