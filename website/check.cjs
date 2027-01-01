const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const {mkdtempSync, cpSync, readFileSync, statSync, existsSync, rmSync} = require('node:fs');
const {tmpdir} = require('node:os');
const {resolve, join, dirname} = require('node:path');
const {execFileSync} = require('node:child_process');
const {runInNewContext} = require('node:vm');
const folder = mkdtempSync(join(tmpdir(), 'encopod-site-'));
const root = resolve(__dirname,'..');
const text = p => readFileSync(join(folder,p),'utf8');
before(() => {
  for (const path of ['website','web/index.html','android/app/src/main/res/font/manrope.ttf',
      'android/app/src/main/res/raw/manrope_license.txt','android/app/src/main/res/raw/privacy.txt']) {
    cpSync(join(root,path), join(folder,path),{recursive:true});
  }
  const env = {...process.env};
  delete env.SITE_URL;
  execFileSync(process.execPath,[join(folder,'website/build.mjs')], {env});
});
after(() => rmSync(folder, {recursive:true,force:true}));

test('the site is static, locally complete and safe to deploy to a project subpath', () => {
  for (const file of ['dist/index.html','dist/player/index.html','dist/privacy/index.html']) {
    const page = text(file);
    assert.ok(!page.includes('{{'));
    for (const [,ref] of page.matchAll(/\s(?:href|src|srcset)="([^"]+)"/g)) {
      if (/^(?:https:\/\/|#|data:)/.test(ref)) continue;
      const path = ref.split('#')[0];
      assert.ok(!path.startsWith('/') && existsSync(join(folder,dirname(file),path)), ref);
    }
  }
  assert.ok(statSync(join(folder,'dist/share.jpg')).size < 1000000);
  assert.match(text('dist/index.html'), /releases\/tag\/v0\.1\.6-beta\.13"/);
  assert.ok(text('dist/index.html').includes('href="https://github.com/Lalitkishore2/enco-pod/blob/main/protocol/COMPATIBILITY.md#android-hardware-controls"'));
  assert.equal(text('dist/SHA256SUMS.txt'),
    '38684e9cd7d095de5eb25c0b384078b5b998f03149d86aa6f755b62566ae0766  Enco-Pod-0.1.6-beta-13.apk\n');
  assert.match(text('dist/player/index.html'), /0\.1\.6 beta/);
});

test('the public Android policy matches every section in the offline app', () => {
  const html = text('dist/privacy/index.html');
  assert.match(text('dist/index.html'), /href="privacy\/"/);
  assert.match(text('dist/sitemap.xml'), /\/privacy\/<\/loc>/);
  assert.match(html, /href="https:\/\/github.com\/Lalitkishore2\/enco-pod\/issues"/);
  const content = html.replace(/<[^>]*>/g,'').replace(/&amp;/g,'&');
  for (const line of text('android/app/src/main/res/raw/privacy.txt').split(/\r?\n/).filter(Boolean)) {
    assert.ok(content.includes(line), line);
  }
});

test('the published site and share card include the GitHub Pages project path', () => {
  const home = 'https://lalitkishore2.github.io/enco-pod';
  const html = text('dist/index.html');
  assert.ok(html.includes('rel="canonical" href="' + home + '/"'));
  assert.ok(html.includes('property="og:image" content="' + home + '/share.jpg"'));
  assert.ok(text('dist/sitemap.xml').includes('<loc>'+home+'/player/</loc>'));
  assert.ok(text('dist/robots.txt').includes('Sitemap: '+home+'/sitemap.xml'));
});

test('both Android buttons download the same signed build directly and keep install help available', () => {
  const page = text('dist/index.html');
  const hero = page.match(/<section class="hero[^]*?<\/section>/)[0];
  assert.match(hero, /class="pill primary" href="player\/index.html"/);
  assert.match(hero, /href="#install"/);
  const direct = 'https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.13/Enco-Pod-0.1.6-beta-13.apk';
  assert.ok(hero.includes('href="' + direct + '"'));
  assert.match(hero,/Build 13 · 3\.16 MB/);
  const guide = page.match(/<details id="install"[^]*?<\/details>/)[0];
  const apk = guide.indexOf(direct);
  for (const phrase of ['File might be harmful', 'App scan recommended', 'Scan app', 'player/index.html']) {
    assert.ok(guide.includes(phrase) && guide.indexOf(phrase) < apk, phrase);
  }
  assert.deepEqual([...page.matchAll(/href="([^"]+\.apk)"/gi)].map(link=>link[1]),[direct,direct]);
  assert.doesNotMatch(page,/3\.07 MB|v0\.1\.6-beta\//);
});

test('each lab preset sends the exact player curve to the review screen', () => {
  const engine = text('dist/sound.js');
  assert.ok(text('web/index.html').includes(engine));
  const {presets,encodeProfile,decodeProfile} = runInNewContext(engine+'\n({presets,encodeProfile,decodeProfile})',
    {TextEncoder,TextDecoder,btoa,atob});
  const lab = [...text('dist/index.html').matchAll(/<button aria-pressed="\w+">([^<]+)<\/button>/g)];
  assert.equal(lab.length,5);
  for(const [,name] of lab) {
    const code = encodeProfile(presets[name],name);
    assert.equal(decodeProfile(code).name,name);
    assert.deepEqual(decodeProfile(code).gains,presets[name]);
  }
});
