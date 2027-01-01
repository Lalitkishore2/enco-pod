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
      'android/app/src/main/res/raw/manrope_license.txt']) {
    cpSync(join(root,path), join(folder,path),{recursive:true});
  }
  execFileSync(process.execPath,[join(folder,'website/build.mjs')]);
});
after(() => rmSync(folder, {recursive:true,force:true}));

test('the site is static, locally complete and safe to deploy to a project subpath', () => {
  for (const file of ['dist/index.html','dist/player/index.html']) {
    const page = text(file);
    assert.ok(!page.includes('{{'));
    for (const [,ref] of page.matchAll(/\s(?:href|src|srcset)="([^"]+)"/g)) {
      if (/^(?:https:\/\/|#|data:)/.test(ref)) continue;
      const path = ref.split('#')[0];
      assert.ok(!path.startsWith('/') && existsSync(join(folder,dirname(file),path)), ref);
    }
  }
  assert.ok(statSync(join(folder,'dist/share.jpg')).size < 1000000);
  assert.match(text('dist/index.html'), /v0\.1\.6-beta\/Enco-Pod\.apk/);
  assert.match(text('dist/SHA256SUMS.txt'), /^[a-f0-9]{64}  Enco-Pod\.apk\n$/);
  assert.match(text('dist/player/index.html'), /0\.1\.6 beta/);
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
