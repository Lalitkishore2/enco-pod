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
  for (const path of ['website','web/index.html','android/app/src/main/assets/models.tsv','android/app/src/main/res/font/manrope.ttf',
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
  assert.match(text('dist/index.html'), /releases\/tag\/v0\.1\.6-beta\.21"/);
  assert.match(text('dist/index.html'), /Setup → Browse models/);
  assert.match(text('dist/index.html'), /Setup → App updates/);
  assert.match(text('dist/index.html'), /Setup → Permissions/);
  assert.match(text('dist/index.html'), /Auto-update/);
  assert.match(text('dist/privacy/index.html'), /unmetered network/);
  assert.match(text('dist/privacy/index.html'), /signing certificate/);
  assert.match(text('dist/index.html'), /Buds → Scan for battery/);
  assert.match(text('dist/index.html'), /Unknown app blocked[^<]*<\/strong>.*Auto Blocker.*player\/index\.html/);
  assert.match(text('dist/privacy/index.html'), /GitHub receives normal web request information/);
  assert.ok(text('dist/index.html').includes('href="https://github.com/Lalitkishore2/enco-pod/blob/main/protocol/COMPATIBILITY.md#android-hardware-controls"'));
  assert.equal(text('dist/SHA256SUMS.txt'),
    'a91d883f1aad65b814f78d4acd2fa59910f0d681177ae59e0c16b220b0ca2014  Enco-Pod-0.1.6-beta-21.apk\n');
  assert.match(text('dist/player/index.html'), /0\.1\.6 beta/);
});

test('the full directory is available without scripts and filterable by type and Android support', () => {
  const page = text('dist/index.html');
  assert.match(page,/href="#models"/);
  assert.match(page,/<section [^>]*id="models"/);
  const groups = [...page.matchAll(/<details><summary>([^<]+) <small>(\d+)<\/small><\/summary><ul>(.*?)<\/ul><\/details>/gs)]
    .map(([,brand,count,list]) => {
      const items = [...list.matchAll(/<li><b>(.*?)<\/b><small>(.*?)<\/small><span>(.*?)<\/span>(?:<p>(.*?)<\/p>)?<\/li>/g)]
        .map(([,b,small,span,p]) => ({
          text:[b,small,span,p].join(' '),
          querySelector:tag => ({textContent:{small,b,span}[tag]})
        }));
      assert.equal(items.length,Number(count),brand);
      const badge = {};
      return {items,badge,querySelector:() => badge,querySelectorAll:() => items};
    });
  const names = groups.flatMap(g => g.items.map(item => item.querySelector('b').textContent));
  assert.ok(names.length >= 600 && groups.length >= 40);
  assert.equal(names.length,new Set(names.map(s => s.toLowerCase())).size);
  const input = {value:'',focus(){this.focused=true;}}, kind = {value:''}, support = {value:''};
  const status = {}, clear = {addEventListener(type,fn){this[type]=fn;}};
  const filters = {hidden:true,addEventListener(type,fn){this[type]=fn;}};
  const nodes = {'model-filters':filters,'model-query':input,'model-results':{children:groups},
    'model-kind':kind,'model-support':support,'model-status':status,'model-clear':clear};
  runInNewContext(text('dist/models.js'),{document:{getElementById:id=>nodes[id]}});
  assert.equal(filters.hidden,false);
  const total = names.length + ' names · ' + groups.length + ' brands';
  assert.equal(status.textContent,total);
  const search = (query,type='',level='') => {
    input.value=query; kind.value=type; support.value=level;
    filters.input();
    const shown = groups.filter(g => !g.hidden);
    return shown.flatMap(g => {
      const visible = g.items.filter(item => !item.hidden);
      assert.equal(g.badge.textContent,visible.length);
      if (shown.length === 1) assert.ok(g.open);
      return visible.map(item => item.text);
    }).join('\n');
  };
  assert.match(search('nord buds 3r'),/EQ presets/);
  assert.doesNotMatch(search('Nord Buds 3r'),/Noise control/);
  assert.match(search('Galaxy Buds+'),/Ambient sound/);
  assert.match(search('space a40'),/Device settings.*Noise control/);
  assert.match(search('T310'),/EQ presets/);
  assert.match(search('earbuds 3 pro'),/Hold modes/);
  assert.match(search('Earfun air 2 nc'),/Spatial audio/);
  assert.match(search('FreeBuds SE 3'),/Battery only/);
  assert.match(search('Rockerz 518'),/Phone controls/);
  assert.match(search('boat 450 pro','Headphones'),/boAt Rockerz 450 Pro/);
  assert.match(search('Nirvanaa 751ANC','Headphones'),/boAt Nirvana 751 ANC/);
  assert.match(search('Rockerz 551ANC','Headphones'),/Rockerz 551 ANC Pro/);
  assert.match(search('Rockerz 255','Neckbands'),/Dual connection/);
  assert.equal(search('Rockerz 255','Headphones'),'');
  assert.match(search('Apple','Headphones'),/AirPods Max 2 Headphones Phone controls/);
  assert.doesNotMatch(search('AirPods','Earbuds'),/Max/);
  assert.match(search('Noise Master Buds Max','Headphones'),/Noise Audio/);
  assert.match(search('WH 1000XM5','Headphones','Device settings'),/Sony WH-1000XM5/);
  assert.equal(search('AirPods Max','Headphones','Device settings'),'');
  assert.match(search('Mini II','Speakers'),/Bose/);
  assert.ok(search('boAt','Headphones').split('\n').length >= 50);
  assert.match(search('Rockerz Plus 450 ANC','Headphones','Device settings'),/Noise control, spatial audio and dual connection/);
  assert.match(search('Nirvana Eutopia 2 ANC','Headphones','Device settings'),/spatial audio/);
  const ch520 = search('WH-CH520','Headphones','Device settings');
  assert.match(ch520,/Factory EQ presets/);
  assert.doesNotMatch(ch520,/Noise control/);
  assert.equal(search('Neverseen 123','Headphones','Battery only'),'');
  assert.match(status.textContent,/No matching models/);
  clear.click();
  assert.ok(input.focused && clear.hidden);
  assert.equal(status.textContent,total);
  assert.ok(groups.every(g => !g.hidden && !g.open && g.items.every(item => !item.hidden)));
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
  const direct = 'https://github.com/Lalitkishore2/enco-pod/releases/download/v0.1.6-beta.21/Enco-Pod-0.1.6-beta-21.apk';
  assert.ok(hero.includes('href="' + direct + '"'));
  assert.match(hero,/Build 21 · 3\.36 MB/);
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
