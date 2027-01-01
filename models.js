// Match the public list locally. Only the Android app can confirm device settings.
(() => {
  const $ = id => document.getElementById(id);
  const filters = $('model-filters');
  if (!filters) return;
  const query = $('model-query');
  const kind = $('model-kind');
  const support = $('model-support');
  const clear = $('model-clear');
  const key = text => text.toLowerCase().replaceAll('+','plus').replace(/[^a-z0-9]/g,'').replace('nirvanaa','nirvana');
  const brands = [...$('model-results').children].map(group => ({
    group,
    count:group.querySelector('summary small'),
    models:[...group.querySelectorAll('li')].map(item => ({
      item,
      name:key(item.querySelector('b').textContent),
      kind:item.querySelector('small').textContent,
      support:item.querySelector('span').textContent
    }))
  }));

  function filter() {
    const terms = query.value.split(/\s+/).map(key).filter(Boolean);
    let total = 0, visible = 0;
    for (const {group,models,count} of brands) {
      let matches = 0;
      for (const model of models) {
        const show = (!kind.value || model.kind === kind.value) &&
          (!support.value || model.support === support.value) &&
          terms.every(term => model.name.includes(term));
        model.item.hidden = !show;
        if (show) matches++;
      }
      count.textContent = matches;
      group.hidden = !matches;
      if (matches) visible++;
      total += matches;
    }
    for (const {group} of brands) {
      group.open = !group.hidden && (visible === 1 || (terms.length > 0 && total <= 24));
    }
    $('model-status').textContent = total
      ? total + (total === 1 ? ' name · ' : ' names · ') + visible + (visible === 1 ? ' brand' : ' brands')
      : 'No matching models. Try a shorter name or clear the filters.';
    clear.hidden = !(query.value || kind.value || support.value);
  }
  filters.addEventListener('input',filter);
  clear.addEventListener('click',() => {
    query.value = kind.value = support.value = '';
    filter();
    query.focus();
  });
  filters.hidden = false;
  filter();
})();
