// presets, bands, buildGraph and the EP1 codec come from the player at build time.
(() => {
  const $ = id => document.getElementById(id);
  const menu = document.querySelector('.menu');
  function openMenu(open) {
    $('nav').classList.toggle('open', open);
    menu.setAttribute('aria-expanded', String(open));
  }
  menu.addEventListener('click', () => openMenu(! $('nav').classList.contains('open')));
  document.addEventListener('click', e => {
    if (!menu.contains(e.target)) openMenu(false);
    const guide = e.target.closest('a[href="#install"],a[href="#webapp"]');
    if (guide) $(guide.hash.slice(1)).open = true;
  });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && $('nav').classList.contains('open')) {
      openMenu(false);
      menu.focus();
    }
  });
  function showGuide() {
    if (location.hash === '#install' || location.hash === '#webapp') {
      const guide = $(location.hash.slice(1));
      guide.open = true;
      guide.querySelector('summary').focus({preventScroll:true});
    }
  }
  window.addEventListener('hashchange', showGuide);
  showGuide();

  const buttons = [...document.querySelectorAll('.profiles button')];
  const description = {
    Cinema:'Lift the lows and bring out the top end.',
    'Deep bass':'Give kick drums and bass lines more weight.',
    Dialogue:'Cut low rumble and bring speech forward.',
    Warm:'Round off bright highs and lift the low mids.',
    Flat:'Listen without any EQ boost or cut.'
  };
  const labels = bands.map((frequency, i) => {
    const band = document.createElement('div');
    band.className = 'band';
    band.style.left = (100 * i / (bands.length - 1)) + '%';
    const text = document.createElement('span');
    text.textContent = frequency >= 1000 ? frequency / 1000 + 'k' : frequency;
    const point = document.createElement('i');
    band.append(text, point);
    document.querySelector('.chart').append(band);
    return point;
  });
  const audio = $('audio');
  let graph, objectURL, current;
  function select(name) {
    const values = presets[name];
    current = name;
    buttons.forEach(button => button.setAttribute('aria-pressed', button.textContent === name));
    const points = values.map((v,i) => {
      const y = (6 - v) * 12.5;
      labels[i].style.top = y / 1.5 + '%';
      return [i * 100, y];
    });
    const path = points.slice(1).reduce((line, [x,y], i) =>
      line + ' C' + (x-55) + ' ' + points[i][1] + ' ' + (x-45) + ' ' + y + ' ' + x + ' ' + y,
      'M0 ' + points[0][1]);
    $('line').setAttribute('d',path);
    $('area').setAttribute('d',path + ' V150 H0 Z');
    document.querySelector('.plot').setAttribute('aria-label',name + ' equalizer. ' +
      values.map((v,i) => bands[i] + ' Hz ' + v + ' dB').join(', '));
    $('description').textContent = description[name];
    $('copyField').hidden = true;
    $('shareStatus').textContent = '';
    $('fine').href = 'player/index.html#eq=' + encodeProfile(values, name);
    graph?.apply(values, true);
  }
  for (const button of buttons) button.addEventListener('click', () => select(button.textContent));
  select('Cinema');
  $('share').addEventListener('click', async () => {
    const link = $('fine').href;
    try {
      await navigator.clipboard.writeText(link);
      if (link === $('fine').href) $('shareStatus').textContent = current + ' link copied. Opens a preview in the web player.';
    } catch {
      if (link !== $('fine').href) return;
      $('copyField').hidden = false;
      $('copyField').value = link;
      $('copyField').select();
      $('shareStatus').textContent = 'Copy the selected link to share this preset.';
    }
  });
  const status = $('audioStatus');
  function transport() {
    $('toggle').setAttribute('aria-label', audio.paused ? 'Play track' : 'Pause track');
    $('toggle').querySelector('use').setAttribute('href', audio.paused ? '#play' : '#pause');
  }
  function discard() {
    audio.pause();
    audio.removeAttribute('src');
    audio.load();
    if (objectURL) URL.revokeObjectURL(objectURL);
    objectURL = null;
  }
  $('choose').onclick = () => $('file').click();
  $('file').onchange = () => {
    const file = $('file').files[0];
    if (!file) return;
    discard();
    objectURL = URL.createObjectURL(file);
    audio.src = objectURL;
    $('choose').querySelector('span').textContent = 'Change track';
    $('toggle').hidden = false;
    status.textContent = file.name + ' · Press play to listen locally.';
    $('file').value = '';
  };
  $('toggle').onclick = async () => {
    if (!audio.paused) { audio.pause(); return; }
    if (!objectURL) return;
    const track = objectURL;
    try {
      if (!graph) {
        const Context = window.AudioContext || window.webkitAudioContext;
        graph = buildGraph(new Context(), audio);
      }
      await graph.ctx.resume();
      if (track !== objectURL) return;
      graph.apply(presets[current], true);
      await audio.play();
    } catch {
      if (track === objectURL) status.textContent = 'Could not play this track. Try another audio file in Safari, Chrome or Edge.';
    }
  };
  audio.onplay = () => { status.textContent = 'Playing locally. Switch presets to compare.'; transport(); };
  audio.onpause = () => { status.textContent = 'Playback paused.'; transport(); };
  audio.onended = () => { status.textContent = 'Track finished.'; transport(); };
  audio.onerror = () => {
    if (objectURL) status.textContent = 'This file could not be read. Try an MP3 or WAV file.';
  };
  navigator.mediaDevices?.addEventListener?.('devicechange', () => {
    if (!audio.paused) audio.pause();
  });
  window.addEventListener('pagehide', e => {
    if (e.persisted) audio.pause();
    else { discard(); graph?.ctx.close(); }
  });
})();
