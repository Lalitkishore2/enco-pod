const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const {mkdtempSync, cpSync, readFileSync, writeFileSync, mkdirSync, statSync, existsSync, rmSync} = require('node:fs');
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
  assert.match(text('dist/index.html'), /releases\/tag\/v0\.1\.6-beta\.18"/);
  assert.match(text('dist/index.html'), /Setup → App updates/);
  assert.match(text('dist/index.html'), /Buds → Scan for battery/);
  assert.match(text('dist/index.html'), /Unknown app blocked[^<]*<\/strong>.*Auto Blocker.*player\/index\.html/);
  assert.match(text('dist/privacy/index.html'), /GitHub receives normal web request information/);
  assert.ok(text('dist/index.html').includes('href="https://github.com/Lalitkishore2/enco-pod/blob/main/protocol/COMPATIBILITY.md#android-hardware-controls"'));
  assert.equal(text('dist/SHA256SUMS.txt'),
    '5a6f366bb0706ab59b056138f769f2485d6aaec0f05bf5bc7080e0b2f431398a  Enco-Pod-0.1.6-beta-18.apk\n');
  assert.match(text('dist/player/index.html'), /0\.1\.6 beta/);
});

test('model search distinguishes direct controls, battery checks and phone tools', () => {
  const page = text('dist/index.html');
  const data = page.match(/id="model-data">([^<]*)<\/script>/)[1];
  const all = JSON.parse(data).flatMap(row => row[2]);
  assert.equal(all.length,new Set(all.map(name => name.toLowerCase())).size);
  const element = () => ({
    children: [], textContent: '',
    append(...nodes) { this.children.push(...nodes); },
    replaceChildren() { this.children.length=0; this.textContent=''; },
    addEventListener(_,fn) { this.render=fn; }
  });
  const input = {...element(),value:''};
  const results = element();
  const nodes = {'model-data':{textContent:data},'model-check':{hidden:true},'model-query':input,'model-results':results};
  runInNewContext(text('dist/models.js'),{document:{createElement:element,getElementById:id=>nodes[id]}});
  const search = query => {
    input.value=query;
    input.render();
    return results.children.flatMap(item=>item.children.map(n=>n.textContent)).join(' ') + results.textContent;
  };
  assert.equal(nodes['model-check'].hidden,false);
  assert.match(search('nord buds 3r'),/EQ presets/);
  assert.doesNotMatch(search('Nord Buds 3r'),/Noise control/);
  assert.match(search('Galaxy Buds+'),/Ambient sound/);
  assert.match(search('space a40'),/Device settings.*Noise control/);
  assert.match(search('T310'),/EQ presets/);
  assert.match(search('earbuds 3 pro'),/Hold modes/);
  assert.match(search('Earfun air 2 nc'),/Spatial audio/);
  assert.match(search('FreeBuds SE 3'),/Battery only/);
  assert.match(search('Rockerz 518'),/Phone controls/);
  assert.match(search('Neverseen 123'),/No listed match/);
  assert.equal(search(''),'');
});

test('the public Android policy matches every section in the app', () => {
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
  const direct = 'https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.18/Enco-Pod-0.1.6-beta-18.apk';
  assert.ok(hero.includes('href="' + direct + '"'));
  assert.match(hero,/Build 18 · 3\.25 MB/);
  const guide = page.match(/<details id="install"[^]*?<\/details>/)[0];
  const apk = guide.indexOf(direct);
  for (const phrase of ['File might be harmful', 'App scan recommended', 'Scan app', 'player/index.html']) {
    assert.ok(guide.includes(phrase) && guide.indexOf(phrase) < apk, phrase);
  }
  assert.deepEqual([...page.matchAll(/href="([^"]+\.apk)"/gi)].map(link=>link[1]),[direct,direct]);
  assert.doesNotMatch(page,/3\.07 MB|v0\.1\.6-beta\//);
});

test('a bundled deployment checks the APK and serves it locally with a release mirror', () => {
  const [hash, apk] = text('dist/SHA256SUMS.txt').trim().split(/ +/);
  const version = apk.match(/-(\d+)\.apk$/)[1];
  const source = join('release','Android-build-'+version,apk);
  const local = join(folder,source);
  const bundle = () => execFileSync(process.execPath,[join(folder,'website/build.mjs'),'--bundle'],{stdio:'pipe'});
  mkdirSync(dirname(local),{recursive:true});
  writeFileSync(local,'invalid');
  assert.throws(bundle,/APK does not match release/);
  assert.ok(!existsSync(join(folder,'dist',apk)));
  if (!existsSync(join(root,source))) return;
  cpSync(join(root,source),local);
  try {
    bundle();
    const page = text('dist/index.html');
    assert.equal(page.split('href="'+apk+'" download="'+apk+'"').length-1,2);
    assert.ok(page.includes('/releases/download/v0.1.6-beta.'+version+'/'+apk+'">GitHub mirror</a>'));
    assert.equal(require('node:crypto').createHash('sha256').update(readFileSync(join(folder,'dist',apk))).digest('hex'),hash);
  } finally {
    execFileSync(process.execPath,[join(folder,'website/build.mjs')]);
  }
});

test('offline player worker caches only the shell and prefers a live update',async () => {
  const html = text('dist/player/index.html'), script = text('dist/player/sw.js');
  assert.ok(html.includes("worker-src 'self'") && html.includes("register('./sw.js'"));
  assert.ok(!script.includes('__PLAYER_VERSION__'));
  const scope='https://example.org/enco-pod/player/', handlers={};
  let assets=[], online=true;
  const cache={addAll:paths=>{assets=[...paths];},match:path=>'cached '+path};
  const removed=[];
  runInNewContext(script,{
    self:{registration:{scope},addEventListener:(event,cb)=>handlers[event]=cb},
    caches:{open:async()=>cache,keys:async()=>['unrelated','encopod:'+scope+'v1'],delete:name=>removed.push(name)},
    fetch:async()=>{if (!online) throw Error('offline'); return 'live';}
  });
  const lifecycle=event=>new Promise(resolve=>handlers[event]({waitUntil:resolve}));
  await lifecycle('install'); await lifecycle('activate');
  assert.deepEqual(removed,['encopod:'+scope+'v1']);
  assert.deepEqual(assets,['index.html','app.webmanifest','icon-180.png','icon-192.png','icon-512.png']);
  for (const file of assets) assert.ok(existsSync(join(folder,'dist/player',file)));
  function open(url,method='GET') {
    let response;
    handlers.fetch({request:{url,method},respondWith:value=>response=value});
    return response;
  }
  assert.equal(await open(scope),'live');
  online=false;
  assert.equal(await open(scope+'index.html#eq=TEST'),'cached index.html');
  for (const path of ['track.wav','../Enco-Pod.apk','private.json']) assert.equal(open(scope+path),undefined);
  assert.equal(open(scope,'POST'),undefined);
  assert.equal(open('https://example.org/'),undefined);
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
