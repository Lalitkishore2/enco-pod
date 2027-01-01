// Local search only. Matching a name here never enables a Bluetooth command.
(() => {
  const panel = document.getElementById('model-check');
  if (!panel) return;
  const input = document.getElementById('model-query');
  const results = document.getElementById('model-results');
  const key = text => text.toLowerCase().replaceAll('+','plus').replace(/[^a-z0-9]/g,'');
  const groups = JSON.parse(document.getElementById('model-data').textContent);
  const models = groups.flatMap(([support,detail,names]) =>
    names.map(name => ({name, support, detail, match:key(name)})));
  function render() {
    results.replaceChildren();
    const query = key(input.value);
    if (!query) return;
    const matches = models.filter(m => m.match.includes(query)).sort((a,b) =>
      a.match.length - b.match.length || a.name.localeCompare(b.name));
    if (!matches.length) {
      results.textContent = 'No listed match. Try the original Bluetooth name. Phone EQ, playback and Find by sound still work with compatible audio outputs.';
      return;
    }
    for (const {name, support, detail} of matches.slice(0,4)) {
      const item = document.createElement('div');
      const title = document.createElement('strong');
      title.textContent = name;
      const hint = document.createElement('span');
      hint.textContent = support + ' · ' + detail;
      item.append(title,hint);
      results.append(item);
    }
    if (matches.length > 4) {
      const more = document.createElement('small');
      more.textContent = matches.length + ' matches. Type more of the model name to narrow the list.';
      results.append(more);
    }
  }
  panel.hidden = false;
  input.addEventListener('input',render);
  render();
})();
