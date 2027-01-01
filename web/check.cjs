// Run “node --test check.cjs” with Node 20+. No media or browser needed.
const test = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const page = readFileSync(path.join(__dirname,'index.html'),'utf8');
const ids = [...page.matchAll(/\bid="([^"]+)"/g)].map(m => m[1]);
const [core, ui] = [...page.matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m => m[1]);
const codec = page.match(/<script data-qr>([\s\S]*?)<\/script>/)?.[1] || '';
const qrGlobals = {TextEncoder,TextDecoder,btoa,atob,Uint8ClampedArray,performance};
const {bands, presets, adjust, mean, restore, clock, easyBands, buildGraph} =
  vm.runInNewContext(core + '\n({bands,presets,adjust,mean,restore,clock,easyBands,buildGraph})');
test('standalone document has unambiguous controls and local markup',() => {
  assert.deepEqual(ids, [...new Set(ids)]);
  for (const [,id] of ui.matchAll(/\$\('([^']+)'\)/g)) assert.ok(ids.includes(id), id);
  for (const [,id] of page.matchAll(/href="#([^"]+)"/g)) assert.ok(ids.includes(id),id);
  assert.doesNotMatch(page, /\b(fetch|WebSocket|XMLHttpRequest|sendBeacon)\b|\b(?:src|href)="https?:/);
  assert.match(page,/default-src 'none'/);
});

test('all presets support every easy slider without changing bands outside it',() => {
  assert.equal(Object.keys(presets).length,10);
  for (const original of Object.values(presets)) {
    const snapshot = original.slice();
    for (const [,indexes] of easyBands) {
      for (let target = -6; target <= 6; target++) {
        const result = adjust(original,indexes,target);
        assert.equal(mean(result,indexes), target);
        assert.equal(result.length, 10);
        result.forEach((v,i) => {
          assert.ok(Number.isInteger(v) && v >= -6 && v <= 6);
          if (!indexes.includes(i)) assert.equal(v,original[i]);
        });
        assert.deepEqual(original,snapshot);
      }
    }
  }
  assert.equal(clock(3661.9),'1:01:01');
});

test('corrupt settings, reserved names and extreme gains are discarded',() => {
  assert.deepEqual(restore('{').A,presets.Cinema);
  const saved = restore(JSON.stringify({
    A:[1], B:[...presets.Flat.slice(0,9),99], active:'C', on:false,
    profiles:[null, {name:'Flat', gains:presets.Flat}, {name:'Good', gains:presets.Warm},
      {name:'Good', gains:presets.Soft}, {name:'bad', gains:[null]}]
  }));
  assert.equal(saved.active,'A');
  assert.equal(saved.on,false);
  assert.deepEqual(saved.B,presets.Dialogue);
  assert.equal(saved.profiles.length,1);
  assert.equal(saved.profiles[0].name,'Good');
});

test('EP1 interoperability, malformed codes, Unicode and safe export',() => {
  const {encodeProfile,decodeProfile} = vm.runInNewContext(core+'\n({encodeProfile,decodeProfile})',{...qrGlobals});
  assert.equal(encodeProfile(presets.Cinema,'Cinema'),'EP1-9987657878-5.Q2luZW1h');
  const flat = 'EP1-6666666666-5';
  assert.equal(encodeProfile(presets.Flat,'Flat'),flat+'.RmxhdA');
  assert.equal(decodeProfile('  '+flat+'\n').name,'Shared EQ');
  const gains = [-6,-5,6,4,5,0,-1,1,4,6];
  for(const name of ['Music 🚆', '🦋'.repeat(16),'優'.repeat(32)]) {
    const result = decodeProfile(encodeProfile(gains,name));
    assert.equal(result.name,name);
    assert.deepEqual([...result.gains],gains);
  }
  for(const code of ['EP2-6666666666-5','EP1-666666666-5','EP1-66666666666-5','EP1-6666666667-5',
    'EP1-66666666D6-5',flat+'.',flat+'.RmxhdA=',flat+'.RmxhdB',flat+'._w',flat+'.wIA',
    flat+'.RmxhdA.#',flat+'.7aCA','x'.repeat(300),'https://example.invalid/']) {
    assert.equal(decodeProfile(code),null,code);
  }
  for (const name of [' bad','bad ','A\nB','b\u2067ad','b\u202ead','bad\u0085','A'.repeat(33),'\ud800']) {
    assert.equal(encodeProfile(presets.Flat,name),flat);
    if (name !== '\ud800') assert.equal(decodeProfile(flat+'.'+Buffer.from(name).toString('base64url')),null);
  }
});

test('offline QR encoder and reader round trip actual black and white module pixels',() => {
  const {qrImage,readQR,encodeProfile,decodeProfile,EQCodec} =
    vm.runInNewContext(codec+'\n'+core+'\n({qrImage,readQR,encodeProfile,decodeProfile,EQCodec})', {...qrGlobals});
  for (const name of ['Cinema','🚝'.repeat(16),'音'.repeat(32)]) {
    const text = encodeProfile(presets.Cinema,name);
    assert.match(qrImage(text),/^data:image\/gif;base64,/);
    const rows = EQCodec.encodeQR(text,'raw',{ecc:'medium',border:4,scale:6});
    const width = rows.length;
    const data = new Uint8ClampedArray(width*width*4).fill(255);
    for(let y=0;y<width;y++) for(let x=0;x<width;x++) {
      const index=4*(y*width+x);
      if(rows[y][x]) data.fill(0,index,index+3);
    }
    const read = readQR({data,width,height:width});
    assert.equal(read,text);
    assert.equal(decodeProfile(read).name,name);
  }
});

class Param {
  value = 1;
  calls = [];
  setValueAtTime(n,t) { this.value = n; this.calls.push([n,t]); }
  setTargetAtTime(n,t) { this.setValueAtTime(n,t); }
  cancelScheduledValues() { this.calls.length = 0; }
  linearRampToValueAtTime(n,t) { this.calls.push([n,t]); }
}
class Link {
  gain = new Param();
  frequency = new Param();
  Q = new Param();
  connect(node) { this.next = node; }
  // An ideal non-overlapping filter for checking gain routing, not a DSP measurement.
  getFrequencyResponse(hz, magnitude) {
    for (let i=0; i<hz.length; i++) magnitude[i] = hz[i] === this.frequency.value ? 10**(this.gain.value/20) : 1;
  }
}
class AudioContext {
  sampleRate = 48000;
  currentTime = 1;
  destination = {};
  state = 'running';
  resume() { return Promise.resolve(); }
  createGain() { return new Link(); }
  createChannelSplitter() { return new Link(); }
  createChannelMerger() { return new Link(); }
  createBiquadFilter() { return new Link(); }
  createMediaElementSource(audio) { return audio.source = new Link(); }
}

test('a single series of peaking filters, with trim, bypass and a scheduled sleep fade',() => {
  for (const rate of [48000,32000]) {
    const ctx = new AudioContext();
    ctx.sampleRate = rate;
    const graph = buildGraph(ctx,{});
    const input = graph.source.next;
    graph.apply(presets.Dialogue,true);
    assert.ok(input.gain.value > 0 && input.gain.value < 1);
    let next = input.next;
    for (const [i,freq] of bands.entries()) {
      if (freq >= rate/2) { assert.equal(graph.filters[i],null); continue; }
      assert.equal(next.type,'peaking');
      assert.equal(next.frequency.value,freq);
      assert.equal(next.gain.value,presets.Dialogue[i]);
      next = next.next;
    }
    assert.equal(next.next.next.next.next,ctx.destination);
    graph.apply(presets.Dialogue,false);
    assert.equal(input.gain.value,1);
    assert.ok(graph.filters.every(f => !f || !f.gain.value));
    graph.schedule(300);
    assert.deepEqual(next.gain.calls,[[1,1],[1,300],[0,301]]);
    graph.schedule(0);
    assert.deepEqual(next.gain.calls,[[1,1]]);
  }
});

test('browser checks peripheral levels and creates a bounded stereo find sound', () => {
  const {batteryPercent,findBuffer} = vm.runInNewContext(core+'\n({batteryPercent,findBuffer})');
  const bytes = (...ns) => new DataView(Uint8Array.from(ns).buffer);
  for (const n of [0,1,75,100]) assert.equal(batteryPercent(bytes(n)), n);
  for (const invalid of [bytes(),bytes(0,1),bytes(101),bytes(255)]) assert.throws(()=>batteryPercent(invalid));
  const ctx = {sampleRate:44100,createBuffer(ch,n,rate) {
    assert.equal(ch,2); assert.equal(n,6*rate);
    const data=[new Float32Array(n),new Float32Array(n)];
    return {getChannelData:i=>data[i],data};
  }};
  for (const side of ['left','right','both']) {
    const {data} = findBuffer(ctx, side);
    data.forEach((samples,i)=>{
      assert.ok(samples.every(v=>Math.abs(v)<.23));
      if (side===['right','left'][i]) return assert.ok(samples.every(v=>v===0));
      let prev=0;
      for(let j=0;j<6;j++) {
        const block=samples.subarray(j*44100,(j+1)*44100);
        const peak=Math.max(...block.subarray(0,6000));
        assert.ok(peak>prev && block.subarray(14700,20700).some(v=>v>.04));
        assert.ok(block.subarray(26000).every(v=>v===0));
        prev=peak;
      }
    });
  }
});

class Element {
  children = [];
  attributes = {};
  style = { setProperty() {} };
  classList = {remove() {},toggle() {}};
  paused = true;
  duration = 123;
  currentTime = 0;
  set textContent(text) { this.children = []; this.text = text; }
  get textContent() { return this.text; }
  appendChild(item) { this.children.push(item); }
  add(item) { this.appendChild(item); }
  focus() {}
  append(...items) { this.children.push(...items); }
  select() { this.selected = true; }
  querySelector() { return this.label ??= new Element(); }
  setAttribute(key,value) { this.attributes[key] = value; }
  load() { this.currentTime = 0; }
  pause() { this.paused = true; }
  play() { this.paused = false; return Promise.resolve(); }
}
function companion(navigator={}) {
  const el = Object.fromEntries(ids.map(id=>[id,new Element()]));
  const events = {}, handlers = {};
  let saved;
  const document = {
    getElementById:id=>el[id],createElement:()=>new Element(),createElementNS:()=>new Element(),
    addEventListener:(event,cb)=>events[event]=cb
  };
  const env = vm.createContext({
    ...qrGlobals,Option:Element,navigator:{...navigator,mediaSession:{setActionHandler:(key,fn)=>handlers[key]=fn}},
    window:{AudioContext,addEventListener:(event,cb)=>events[event]=cb},document,
    setTimeout,clearTimeout, setInterval,clearInterval,Date,
    URL:{createObjectURL:file=>'blob:'+file.name,revokeObjectURL(){}},
    localStorage:{getItem:()=>null,setItem:(key,value)=>saved=value}
  });
  for (const script of [codec,core,ui]) vm.runInContext(script,env);
  return {el,events,handlers,read:()=>restore(saved)};
}

test('web battery is optional, read-only and drops stale reports on device change', async () => {
  const offline = companion().el;
  await offline.checkLevel.onclick();
  assert.match(offline.level.textContent,/Bluetooth settings/);
  let value=0, finish;
  function peripheral(name) {
    const device = new EventTarget();
    device.name = name;
    device.gatt = {
      connected:true, disconnect(){ this.connected=false; },
      getPrimaryServices:async service=>{
        assert.equal(service,'battery_service');
        return [{getCharacteristic:async id=>{
          assert.equal(id,'battery_level');
          return {readValue:()=> value===null ? new Promise(resolve=>finish=resolve) :
            new DataView(Uint8Array.from([value]).buffer)};
        }}];
      }
    };
    return device;
  }
  const first=peripheral('Headphones'), second=peripheral('Speaker');
  let chosen=first;
  const {el,events}=companion({bluetooth:{requestDevice:async options=>{
    assert.deepEqual([...options.optionalServices],['battery_service']);
    return chosen;
  }}});
  await el.checkLevel.onclick();
  assert.match(el.level.textContent,/Headphones.*0%.*Low/);
  value=null;
  const pending = el.refreshLevel.onclick();
  await new Promise(resolve=>setImmediate(resolve));
  chosen=second; value=67;
  await el.checkLevel.onclick();
  assert.equal(first.gatt.connected,false);
  finish(new DataView(new Uint8Array([88]).buffer));
  await pending;
  assert.match(el.level.textContent,/Speaker.*67%/);
  second.dispatchEvent(new Event('gattserverdisconnected'));
  assert.equal(el.levelMeter.hidden,true);
  assert.doesNotMatch(el.level.textContent,/%/);
  events.pagehide({persisted:true});
});

test('saved mixes restore both EQ slots, balance, mono and volume without changing the queue',async () => {
  const {el,read,handlers}=companion();
  el.volume.value='37'; el.volume.oninput();
  el.balance.value='-24'; el.balance.oninput();
  el.mono.onclick(); el.B.onclick();
  el.mixName.value='Kitchen';
  el.saveMix.onclick();
  el.center.onclick();el.reset.onclick();el.A.onclick();el.mono.onclick();
  el.files.files=[{name:'One'},{name:'Two'}];el.files.onchange();
  handlers.nexttrack();
  assert.equal(el.title.textContent,'Two');
  el.setupList.children[0].children[0].onclick();
  const saved=read();
  assert.equal(saved.active,'B'); assert.deepEqual(saved.B,presets.Dialogue);
  assert.equal(saved.volume,37);assert.equal(saved.balance,-24);assert.equal(saved.mono,true);
  assert.equal(el.title.textContent,'Two');
  handlers.previoustrack();assert.equal(el.title.textContent,'One');
  handlers.seekto({seekTime:1000});assert.equal(el.audio.currentTime,123);
  handlers.stop();assert.equal(el.audio.currentTime,0);
  const invalid=restore('{"balance":-999,"volume":900,"setups":[null,{"name":"x"}]}');
  assert.equal(invalid.balance,0);assert.equal(invalid.volume,100);assert.equal(invalid.setups.length,0);
});

test('links preview a valid curve, reject malformed codes and never overwrite a saved slot on open', () => {
  for(const code of ['EP1-9987657878-5.Q2luZW1h','EP1-9987657878-6','bogus','x'.repeat(300)]) {
    const el = Object.fromEntries(ids.map(id=>[id,new Element()]));
    el.incoming.hidden = true;
    let writes = 0;
    const env = vm.createContext({
      ...qrGlobals, Option:Element, navigator:{},
      window:{AudioContext,addEventListener(){},location:{hash:'#eq='+code}},
      document:{getElementById:id=>el[id],createElement:()=>new Element(),
        createElementNS:()=>new Element(),addEventListener(){}},
      localStorage:{getItem:()=>null,setItem:()=>writes++}
    });
    for(const script of [codec,core,ui]) vm.runInContext(script,env);
    assert.equal(el.incoming.hidden,false);
    assert.equal(el.applyCode.disabled,!code.endsWith('.Q2luZW1h'));
    if (!el.applyCode.disabled) assert.equal(el.incomingName.textContent,'Cinema');
    el.closeImport.onclick();
    assert.equal(writes,0);
  }
});

test('offline user flow with local file mocks, A/B, profile library, playback and timer',async () => {
  const el = Object.fromEntries(ids.map(id=>[id,new Element()]));
  el.library.hidden = true;
  const document = {
    getElementById: id => el[id], createElement: () => new Element(),
    createElementNS: () => new Element(), addEventListener() {}
  };
  let value, tick, time = 0;
  const revoked = [];
  const env = vm.createContext({
    ...qrGlobals,
    document,Option:Element,window:{AudioContext,addEventListener() {}},navigator:{},
    localStorage:{getItem:()=>null,setItem:(key,str)=>value=str},
    Date:{now:()=>time},setInterval:fn=>tick=fn,clearInterval:()=>tick=null,
    URL:{createObjectURL:f=>'blob:'+f.name,revokeObjectURL:u=>revoked.push(u)}
  });
  vm.runInContext(codec,env);
  vm.runInContext(core,env);
  vm.runInContext(ui,env);
  assert.equal(el.bands.children.length,3);
  el.fine.onclick();
  assert.equal(el.bands.children.length,10);
  const slider = el.bands.children[0].children[1];
  slider.value = 5;
  slider.oninput();
  slider.onchange();
  assert.equal(JSON.parse(value).A[0],5);
  el.save.onclick();
  el.profileName.value='Studio';
  el.profileName.oninput();
  el.store.onclick();
  assert.equal(el.presetLabel.textContent,'Studio');
  el.shareQR.onclick();
  assert.match(el.qrImage.src,/^data:image\/gif;base64,/);
  assert.match(el.shortCode.textContent,/^EP1-[0-9ABC]{10}-[0-9ABC]$/);
  await el.copyCode.onclick();
  assert.equal(el.manualCopy.selected,true);
  const beforeImport = JSON.parse(value);
  el.importQR.onclick();
  el.enterCode.value='EP1-9987657878-5.U3R1ZGlv';
  el.enterCode.oninput();
  assert.equal(el.applyCode.disabled,false);
  assert.deepEqual(JSON.parse(value),beforeImport);
  el.enterCode.value='EP1-9987657878-1';
  el.enterCode.oninput();
  assert.equal(el.applyCode.disabled,true);
  el.applyCode.onclick();
  assert.deepEqual(JSON.parse(value),beforeImport);
  el.enterCode.value='EP1-9987657878-5.U3R1ZGlv';
  el.enterCode.oninput();
  el.applyCode.onclick();
  assert.deepEqual(JSON.parse(value).A,[...presets.Cinema]);
  assert.deepEqual(JSON.parse(value).B,beforeImport.B);
  assert.deepEqual(JSON.parse(value).profiles,beforeImport.profiles);
  el.save.onclick();
  assert.notEqual(el.profileName.value,'Studio');
  el.undo.onclick();
  assert.deepEqual(JSON.parse(value).A,beforeImport.A);
  el.importQR.onclick();
  el.enterCode.value='EP1-6666666666-5';
  el.enterCode.oninput();
  el.B.onclick();
  el.applyCode.onclick();
  assert.deepEqual(JSON.parse(value).B,beforeImport.B);
  el.A.onclick();
  el.B.onclick();
  assert.equal(el.presetLabel.textContent,'Dialogue');
  el.A.onclick();
  el.reset.onclick();
  assert.equal(el.presetLabel.textContent,'Flat');
  el.undo.onclick();
  assert.equal(el.presetLabel.textContent,'Studio');
  el.files.files = [{name:'private1.mp3'},{name:'private2.m4a'}];
  el.files.onchange();
  assert.ok(el.audio.paused);
  await el.play.onclick();
  assert.ok(!el.audio.paused);
  el.seek.value = 23;
  el.seek.oninput();
  el.seek.onchange();
  assert.equal(el.audio.currentTime,23);
  el.nextTrack.onclick();
  assert.deepEqual(revoked,['blob:private1.mp3']);
  el.timer.value = '5';
  el.timer.onchange();
  time = 300001;
  tick();
  assert.ok(el.audio.paused);
  assert.equal(tick,null);
  assert.doesNotMatch(value,/private[12]/);
  el.importQR.onclick();
  el.imageFile.files = [{type:'image/png', size:17*1024*1024}];
  await el.imageFile.onchange();
  assert.match(el.scanStatus.textContent,/16 MB/);
  assert.equal(el.applyCode.disabled,true);
  const sample = 'EP1-9987657878-5.U29mYQ';
  const rows = env.EQCodec.encodeQR(sample,'raw',{scale:5,border:4,ecc:'medium'});
  const data = new Uint8ClampedArray(rows.flat().flatMap(v=>v?[0,0,0,255]:[255,255,255,255]));
  const width = rows.length;
  env.Image = class {
    naturalWidth = width;
    naturalHeight = width;
    set src(_) { Promise.resolve().then(()=> this.onload()); }
  };
  document.createElement = tag => tag === 'canvas' ? {getContext:()=>({
    fillRect(){},drawImage(){},getImageData:()=>({data,width,height:width})
  })} : new Element();
  el.camera.files = [{name:'snapshot.jpg',type:'image/jpeg',size:14000}];
  const request = el.camera.onchange();
  el.closeImport.onclick();
  await request;
  assert.equal(el.applyCode.disabled,true);
  el.importQR.onclick();
  await el.camera.onchange();
  assert.equal(el.incomingName.textContent,'Sofa');
  assert.equal(el.gainSummary.children.length,10);
  assert.deepEqual(revoked.slice(-2),['blob:snapshot.jpg','blob:snapshot.jpg']);
  el.applyCode.onclick();
  el.save.onclick();
  assert.equal(el.profileName.value,'Sofa');
  el.store.onclick();
  el.presets.value='Sofa';
  el.presets.onchange();
  el.shareQR.onclick();
  assert.equal(el.manualCopy.value,sample);
  assert.doesNotMatch(value,/snapshot\.jpg/);
});
