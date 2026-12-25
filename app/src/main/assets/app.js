'use strict';
const App = (() => {
  const $ = id => document.getElementById(id);
  const native = window.Android;
  const read = (key, fallback) => {
    try { return JSON.parse(native.load(key)) || fallback; } catch (e) { return fallback; }
  };
  const write = (key, value) => native.save(key, JSON.stringify(value));

  const settings = Object.assign({
    lang: 'auto', material: false, theme: 'auto', altitude: 65, accuracy: 3, interval: 1000, jitter: 0,
    joystickSpeed: 7, autostart: false, satellite: false, speed: 5, repeat: 0
  }, read('settings', {}));
  let favorites = read('favorites', []);
  let history = read('history', []);
  const view = read('view', { point: [55.030200, 82.920400], route: [], mode: 'point', zoom: 13 });

  let mode = view.mode;
  let point = view.point;
  let route = view.route;
  let live = { running: false };
  const MAX_POINTS = 1000;
  let started = 0; // время запроса запуска, чтобы не мигать кнопкой

  // ---------- язык ----------
  const STRINGS = {
    search_hint: ['Address or 55.0302, 82.9204', 'Адрес или 55.0302, 82.9204'], find: ['Search', 'Найти'],
    saved: ['Favorites and history', 'Избранное и история'], settings: ['Settings', 'Настройки'],
    point: ['Point', 'Точка'], route: ['Route', 'Маршрут'], layer: ['Map layer', 'Слой карты'],
    joystick: ['Joystick', 'Джойстик'], center: ['Go to marker', 'К маркеру'],
    warning: ['FakeGPS is not selected as the mock location app. Set up', 'FakeGPS не выбран для фиктивных местоположений. Настроить'],
    add_fav: ['Add to favorites', 'В избранное'], share: ['Share', 'Поделиться'],
    walk: ['Walk 5', 'Пешком 5'], bike: ['Bike 15', 'Вело 15'], car: ['Car 60', 'Авто 60'], plane: ['Plane 800', 'Самолёт 800'],
    speed_field: ['Speed, km/h', 'Скорость, км/ч'], repeat: ['Repeat', 'Повтор'], once: ['Once', 'Один раз'],
    loop: ['Loop', 'По кругу'], pingpong: ['There and back', 'Туда-обратно'], undo: ['Remove point', 'Убрать точку'],
    clear: ['Clear', 'Очистить'], close: ['Close', 'Закрыть'],
    m: ['m', 'м'], km: ['km', 'км'], h: ['h', 'ч'], min: ['min', 'мин'], s: ['s', 'с'],
    stop_route_first: ['Stop the route first', 'Сначала остановите маршрут'],
    tap_map: ['Tap the map to choose a place', 'Нажмите на карту, чтобы выбрать место'],
    you_are_at: ['You are now at ', 'Сейчас вы в '], mocking: ['Location is being mocked', 'Местоположение подменяется'],
    route_done: ['Route finished', 'Маршрут пройден'], paused: ['Paused', 'Пауза'], moving: ['Moving along the route', 'Движение по маршруту'],
    need_two_hint: ['Mark at least two points on the map', 'Отметьте на карте минимум две точки'], points: ['Points: ', 'Точек: '],
    start: ['Start', 'Старт'], stop: ['Stop', 'Стоп'], pause: ['Pause', 'Пауза'], resume: ['Resume', 'Продолжить'],
    start_route: ['Start route', 'Начать маршрут'], move_here: ['Move here', 'Переместиться сюда'],
    need_two: ['At least two points are needed', 'Нужно минимум две точки'], too_many: ['Too many points', 'Слишком много точек'],
    setup: ['Phone setup', 'Настройка телефона'],
    setup1: ['1. If there is no “Developer options” menu: open “About phone” and tap “Build number” 7 times.', '1. Если нет меню «Для разработчиков»: откройте «О телефоне» и 7 раз нажмите на «Номер сборки».'],
    open_about: ['Open “About phone”', 'Открыть «О телефоне»'],
    setup2: ['2. In “Developer options” find “Select mock location app” and choose FakeGPS.', '2. В меню «Для разработчиков» найдите «Приложение для фиктивных местоположений» и выберите FakeGPS.'],
    open_dev: ['Open developer options', 'Открыть настройки разработчика'],
    setup3: ['3. So that the system does not stop mocking, turn off battery restrictions for FakeGPS.', '3. Чтобы система не отключала подмену, снимите для FakeGPS ограничения батареи.'],
    open_battery: ['Open battery settings', 'Открыть настройки батареи'],
    search: ['Search', 'Поиск'], searching: ['Searching…', 'Ищем…'], nothing: ['Nothing found', 'Ничего не найдено'],
    search_fail: ['Search is unavailable. Check your connection.', 'Поиск недоступен. Проверьте интернет.'],
    route_points: ['Route, points: ', 'Маршрут, точек: '], rename: ['Rename', 'Имя'], del: ['Delete', 'Удалить'],
    history: ['History', 'История'], saved_title: ['Saved', 'Сохранённое'], favorites: ['Favorites', 'Избранное'],
    empty: ['Nothing here yet', 'Пока пусто'], export: ['Export', 'Экспорт'], import: ['Import', 'Импорт'],
    clear_history: ['Clear history', 'Очистить историю'], name: ['Name', 'Название'], save: ['Save', 'Сохранить'],
    untitled: ['Untitled', 'Без имени'], bad_file: ['This is not a FakeGPS file.', 'Это не файл FakeGPS.'],
    language: ['Language', 'Язык'], auto: ['System default', 'Как в системе'], theme: ['Theme', 'Тема'],
    light: ['Light', 'Светлая'], dark: ['Dark', 'Тёмная'], material: ['Material theme and icon', 'Material тема и значок'],
    material_note: ['Android 12+ uses wallpaper colors. The home screen icon changes after you leave the app.', 'На Android 12+ берутся цвета обоев. Значок на рабочем столе меняется после выхода из приложения.'],
    accuracy: ['Accuracy, m', 'Точность, м'], altitude: ['Altitude, m', 'Высота, м'],
    interval: ['Update interval, ms', 'Интервал обновления, мс'], jitter: ['Random jitter, m (0 = off)', 'Случайное дрожание, м (0 — выключено)'],
    movement: ['Movement', 'Движение'], joy_speed: ['Joystick speed, km/h', 'Скорость джойстика, км/ч'],
    app: ['App', 'Приложение'], autostart: ['Start after reboot', 'Запускать после перезагрузки'],
    fav_route: ['Route ', 'Маршрут '], need_route: ['Build a route first', 'Сначала постройте маршрут'],
    added: ['Added to favorites', 'Добавлено в избранное'], start_first: ['Press “Start” first', 'Сначала нажмите «Старт»']
  };
  let lang = 'en';
  const t = key => STRINGS[key][lang === 'ru' ? 1 : 0];

  function applyLanguage() {
    lang = settings.lang === 'ru' || settings.lang === 'en' ? settings.lang : native.systemLang();
    document.documentElement.lang = lang;
    document.querySelectorAll('[data-t]').forEach(e => { e.textContent = t(e.dataset.t); });
    document.querySelectorAll('[data-label]').forEach(e => e.setAttribute('aria-label', t(e.dataset.label)));
    document.querySelectorAll('[data-ph]').forEach(e => { e.placeholder = t(e.dataset.ph); });
  }

  // ---------- карта ----------
  const map = L.map('map', { zoomControl: false, worldCopyJump: true }).setView(point, view.zoom);
  map.attributionControl.setPrefix(false);
  map.attributionControl.setPosition('topright');
  const streets = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',
    { maxZoom: 19, className: 'street', attribution: '© OpenStreetMap' });
  const satellite = L.tileLayer(
    'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
    { maxZoom: 19, attribution: '© Esri' });
  (settings.satellite ? satellite : streets).addTo(map);

  const pinIcon = L.divIcon({
    className: 'pin', iconSize: [40, 40], iconAnchor: [20, 37],
    html: '<svg viewBox="0 0 24 24"><path d="M12 2a7 7 0 0 0-7 7c0 5.200 7 13 7 13s7-7.800 7-13a7 7 0 0 0-7-7zm0 9.500a2.500 2.500 0 1 1 0-5 2.500 2.500 0 0 1 0 5z"/></svg>'
  });
  const marker = L.marker(point, { icon: pinIcon, draggable: true, zIndexOffset: 1000 }).addTo(map);
  const line = L.polyline([], { className: 'route-line', weight: 4 }).addTo(map);
  const dots = L.layerGroup().addTo(map);

  const wrap = ll => {
    const w = L.latLng(ll).wrap();
    return [+Math.max(-89.9999, Math.min(89.9999, w.lat)).toFixed(6), +w.lng.toFixed(6)];
  };

  map.on('click', e => {
    if (mode === 'point') point = wrap(e.latlng);
    else if (live.running && live.route) return toast(t('stop_route_first'));
    else if (route.length >= MAX_POINTS) return toast(t('too_many'));
    else route.push(wrap(e.latlng));
    render();
    persist();
  });
  marker.on('dragend', () => { point = wrap(marker.getLatLng()); render(); persist(); });
  map.on('moveend', persist);

  function persist() {
    write('view', { point, route, mode, zoom: map.getZoom() });
  }

  // ---------- расчёты ----------
  function meters(a, b) {
    return map.distance(a, b);
  }
  const routeLength = () => route.reduce((s, p, i) => i ? s + meters(route[i - 1], p) : 0, 0);
  const distanceText = m => m < 1000 ? Math.round(m) + ' ' + t('m') : (m / 1000).toFixed(m < 100000 ? 2 : 0) + ' ' + t('km');
  function duration(sec) {
    const total = Math.round(sec);
    const h = Math.floor(total / 3600), m = Math.floor(total % 3600 / 60), s = total % 60;
    return h ? h + ' ' + t('h') + ' ' + m + ' ' + t('min') : m ? m + ' ' + t('min') + ' ' + s + ' ' + t('s') : s + ' ' + t('s');
  }
  const coords = p => p[0].toFixed(6) + ', ' + p[1].toFixed(6);

  // ---------- отрисовка ----------
  function render() {
    const running = live.running;
    const moving = running && (live.joystick || (live.route && mode === 'route'));
    const actual = running ? [live.lat, live.lng] : null;
    $('routePanel').hidden = mode !== 'route';
    document.querySelectorAll('#modeSwitch button').forEach(b => b.classList.toggle('on', b.dataset.mode === mode));

    line.setLatLngs(mode === 'route' ? route : []);
    dots.clearLayers();
    if (mode === 'route') {
      route.forEach((p, i) => L.marker(p, {
        interactive: false,
        icon: L.divIcon({ className: 'dot', iconSize: [24, 24], html: String(i + 1) })
      }).addTo(dots));
    }

    // в режиме точки маркер — выбранное место, в движении — фактическое положение
    const shown = moving ? actual : mode === 'point' ? point : actual || route[0];
    if (shown) {
      marker.setLatLng(shown);
      marker.addTo(map);
    } else {
      marker.remove();
    }
    if (mode === 'point' && !moving) marker.dragging && marker.dragging.enable();
    else marker.dragging && marker.dragging.disable();

    const elsewhere = running && mode === 'point' && !moving && meters(point, actual) > 1;
    if (mode === 'point') {
      $('title').textContent = coords(moving ? actual : point);
      $('subtitle').textContent = !running ? t('tap_map')
        : elsewhere ? t('you_are_at') + coords(actual) : t('mocking');
    } else {
      const len = routeLength();
      $('title').textContent = route.length < 2 ? t('route') : distanceText(len) + ' · ' + duration(len / (settings.speed / 3.6));
      $('subtitle').textContent = running && live.route
        ? (live.finished ? t('route_done') : live.paused ? t('paused') : t('moving'))
        : route.length < 2 ? t('need_two_hint') : t('points') + route.length;
    }

    const onRoute = running && live.route;
    $('toggle').textContent = running ? t('stop') : t('start');
    $('pause').hidden = !onRoute || live.finished;
    $('pause').textContent = live.paused ? t('resume') : t('pause');
    $('teleport').hidden = !(elsewhere || (running && !live.route && mode === 'route' && route.length > 1));
    $('teleport').textContent = mode === 'route' ? t('start_route') : t('move_here');
    $('undo').disabled = $('clear').disabled = $('repeat').disabled = !!onRoute;
    $('joystick').classList.toggle('on', !!live.joystick);
    document.querySelectorAll('#speeds button').forEach(b => b.classList.toggle('on', +b.dataset.speed === settings.speed));
  }

  // ---------- запуск ----------
  function launch() {
    if (!native.canMock()) return showSetup();
    if (mode === 'route' && route.length < 2) return toast(t('need_two'));
    const points = mode === 'route' ? route : [point];
    native.start(JSON.stringify({ points, mode: settings.repeat, speed: settings.speed / 3.6 }));
    if (mode === 'point') {
      history = [{ points }].concat(history.filter(h => coords(h.points[0]) !== coords(point))).slice(0, 30);
      write('history', history);
    }
    started = Date.now();
  }

  function poll() {
    let next;
    try { next = JSON.parse(native.state()); } catch (e) { return; }
    const changed = JSON.stringify(next) !== JSON.stringify(live);
    const first = next.running && !live.running;
    live = next;
    if (changed) {
      if (first && live.route) mode = 'route';
      else if (first) point = [live.lat, live.lng];
      render();
      if (live.running && (live.route || live.joystick) && !live.paused && !map.getBounds().pad(-0.2).contains([live.lat, live.lng])) {
        map.panTo([live.lat, live.lng]);
      }
      // после остановки джойстика запоминаем место, где оказались
      if (live.running && live.joystick) point = [live.lat, live.lng];
    }
    if (started && (live.running || Date.now() - started > 3000)) started = 0;
  }

  // ---------- диалоги ----------
  function el(tag, props, ...children) {
    const e = Object.assign(document.createElement(tag), props);
    e.append(...children);
    return e;
  }
  function openSheet(title, ...content) {
    searchId++;
    $('sheetTitle').textContent = title;
    $('sheetBody').replaceChildren(...content);
    $('sheet').hidden = false;
  }
  let searchId = 0; // ответ поиска не должен открывать уже закрытое окно
  const closeSheet = () => { searchId++; $('sheet').hidden = true; };

  let toastTimer;
  function toast(text) {
    $('toast').textContent = text;
    $('toast').hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { $('toast').hidden = true; }, 2500);
  }

  function showSetup() {
    openSheet(t('setup'),
      el('p', { textContent: t('setup1') }),
      el('button', { className: 'tonal wide', textContent: t('open_about'), onclick: () => native.aboutPhone() }),
      el('p', { textContent: t('setup2') }),
      el('button', { className: 'filled wide', textContent: t('open_dev'), onclick: () => native.developerSettings() }),
      el('p', { textContent: t('setup3') }),
      el('button', { className: 'tonal wide', textContent: t('open_battery'), onclick: () => native.batterySettings() }));
  }

  function goTo(lat, lng) {
    mode = 'point';
    point = wrap([lat, lng]);
    map.setView(point, Math.max(map.getZoom(), 15));
    closeSheet();
    render();
    persist();
  }

  function parseCoords(text) {
    const m = text.trim().match(/^(-?\d+(?:\.\d+)?)\s*[,; ]\s*(-?\d+(?:\.\d+)?)$/);
    return m && Math.abs(+m[1]) <= 90 && Math.abs(+m[2]) <= 180 ? [+m[1], +m[2]] : null;
  }

  function placeItem(name, detail, onclick, ...actions) {
    return el('div', { className: 'item' },
      el('button', { className: 'main', onclick },
        el('div', { textContent: name }), el('div', { className: 'muted', textContent: detail })),
      ...actions);
  }

  async function search(e) {
    e.preventDefault();
    const q = $('query').value.trim();
    if (!q) return;
    $('query').blur();
    const c = parseCoords(q);
    if (c) return goTo(c[0], c[1]);
    openSheet(t('search'), el('p', { textContent: t('searching') }));
    const id = searchId;
    const abort = new AbortController();
    const timer = setTimeout(() => abort.abort(), 15000);
    let content;
    try {
      const r = await fetch('https://nominatim.openstreetmap.org/search?format=json&limit=10&accept-language=' + lang +
        '&q=' + encodeURIComponent(q), { signal: abort.signal });
      if (!r.ok) throw new Error(r.status);
      const found = await r.json();
      content = found.length
        ? found.map(f => placeItem(f.display_name.split(',')[0], f.display_name, () => goTo(+f.lat, +f.lon)))
        : [el('p', { textContent: t('nothing') })];
    } catch (err) {
      content = [el('p', { textContent: t('search_fail') })];
    } finally {
      clearTimeout(timer);
    }
    if (id === searchId) openSheet(t('search'), ...content);
  }

  function use(entry) {
    if (entry.points.length === 1) return goTo(entry.points[0][0], entry.points[0][1]);
    if (live.running && live.route) return toast(t('stop_route_first')), closeSheet();
    mode = 'route';
    route = entry.points.slice();
    map.fitBounds(route, { padding: [60, 160] });
    closeSheet();
    render();
    persist();
  }

  function showSaved() {
    const describe = e => e.points.length > 1 ? t('route_points') + e.points.length : coords(e.points[0]);
    const favItems = favorites.map((f, i) => placeItem(f.name, describe(f), () => use(f),
      el('button', { className: 'text', textContent: t('rename'), onclick: () => askName(f.name, n => { f.name = n; write('favorites', favorites); showSaved(); }) }),
      el('button', { className: 'text', textContent: t('del'), onclick: () => { favorites.splice(i, 1); write('favorites', favorites); showSaved(); } })));
    const histItems = history.map(h => placeItem(coords(h.points[0]), t('history'), () => use(h)));
    openSheet(t('saved_title'),
      el('h3', { textContent: t('favorites') }),
      ...(favItems.length ? favItems : [el('p', { className: 'muted', textContent: t('empty') })]),
      el('div', { className: 'row' },
        el('button', { className: 'tonal grow', textContent: t('export'), onclick: () => native.exportFile(JSON.stringify({ favorites, history }, null, 1)) }),
        el('button', { className: 'tonal grow', textContent: t('import'), onclick: () => native.importFile() })),
      el('h3', { textContent: t('history') }),
      ...(histItems.length ? histItems : [el('p', { className: 'muted', textContent: t('empty') })]),
      el('button', { className: 'text wide', textContent: t('clear_history'), onclick: () => { history = []; write('history', history); showSaved(); } }));
  }

  function askName(initial, done) {
    const input = el('input', { value: initial, maxLength: 80 });
    openSheet(t('name'),
      el('label', { className: 'field' }, input),
      el('button', { className: 'filled wide', textContent: t('save'), onclick: () => done(input.value.trim() || initial) }));
  }

  function imported(text) {
    const valid = e => e && Array.isArray(e.points) && e.points.length && e.points.length <= MAX_POINTS &&
      e.points.every(p => Array.isArray(p) && Number.isFinite(p[0]) && Number.isFinite(p[1]) &&
        Math.abs(p[0]) <= 90 && Math.abs(p[1]) <= 180);
    const clean = e => ({ points: e.points.map(p => [p[0], p[1]]) });
    const merge = (old, added) => {
      const known = new Set(old.map(e => JSON.stringify(e.points)));
      return old.concat(added.filter(e => {
        const key = JSON.stringify(e.points);
        return !known.has(key) && known.add(key);
      }));
    };
    try {
      const data = JSON.parse(text);
      if (!Array.isArray(data.favorites) && !Array.isArray(data.history)) throw new Error('format');
      favorites = merge(favorites, (data.favorites || []).filter(valid)
        .map(f => Object.assign({ name: String(f.name || t('untitled')).slice(0, 80) }, clean(f)))).slice(0, 500);
      history = merge(history, (data.history || []).filter(valid).map(clean)).slice(0, 30);
      write('favorites', favorites);
      write('history', history);
      showSaved();
    } catch (e) {
      openSheet(t('import'), el('p', { textContent: t('bad_file') }));
    }
  }

  // ---------- настройки и тема ----------
  // базовая палитра Material 3 для Android без динамических цветов
  const BASELINE = {
    accent1_100: '#EADDFF', accent1_200: '#D0BCFF', accent1_600: '#6750A4', accent1_700: '#4F378B', accent1_800: '#381E72',
    accent1_900: '#21005D', neutral1_10: '#FFFBFE', neutral1_50: '#F4EFF4', neutral1_100: '#E6E1E5', neutral1_800: '#2B2930',
    neutral1_900: '#1C1B1F', neutral2_200: '#CAC4D0', neutral2_700: '#49454F'
  };
  const VARS = ['pin', 'bg', 'surface', 'surface2', 'text', 'muted', 'primary', 'on-primary', 'tonal', 'on-tonal', 'line'];

  function applyTheme() {
    const dark = settings.theme === 'dark' || (settings.theme === 'auto' && native.systemDark());
    const root = document.documentElement;
    root.dataset.theme = dark ? 'dark' : 'light';
    VARS.forEach(v => root.style.removeProperty('--' + v));
    if (settings.material) {
      let system = {};
      try { system = JSON.parse(native.palette()); } catch (e) { /* остаётся базовая */ }
      const c = Object.assign({}, BASELINE, system);
      const values = dark
        ? [c.accent1_200, c.neutral1_900, c.neutral1_900, c.neutral1_800, c.neutral1_100, c.neutral2_200,
          c.accent1_200, c.accent1_800, c.accent1_700, c.accent1_100, c.neutral2_700]
        : [c.accent1_600, c.neutral1_10, c.neutral1_10, c.neutral1_50, c.neutral1_900, c.neutral2_700,
          c.accent1_600, '#FFFFFF', c.accent1_100, c.accent1_900, c.neutral2_200];
      VARS.forEach((v, i) => root.style.setProperty('--' + v, values[i]));
    }
    native.systemBars(dark, getComputedStyle(root).getPropertyValue('--bg').trim());
  }

  function showSettings() {
    const save = () => write('settings', settings);
    const number = (key, label, min, max) => {
      const input = el('input', { type: 'number', min, max, step: 'any', value: settings[key], inputMode: 'decimal' });
      input.onchange = () => {
        const v = parseFloat(input.value);
        if (Number.isFinite(v)) settings[key] = Math.max(min, Math.min(max, v));
        input.value = settings[key];
        save();
      };
      return el('label', { className: 'field' }, t(label), input);
    };
    const choice = (key, label, options, changed) => {
      const select = el('select', {}, ...options.map(([value, text]) => el('option', { value, textContent: text })));
      select.value = settings[key];
      select.onchange = () => { settings[key] = select.value; save(); changed(); };
      return el('label', { className: 'field' }, t(label), select);
    };
    const check = (key, label, changed) => {
      const box = el('input', { type: 'checkbox', checked: settings[key] });
      box.onchange = () => { settings[key] = box.checked; save(); changed(); };
      return el('label', { className: 'check' }, t(label), box);
    };

    openSheet(t('settings'),
      choice('lang', 'language', [['auto', t('auto')], ['ru', 'Русский'], ['en', 'English']], () => {
        applyLanguage();
        render();
        showSettings();
      }),
      choice('theme', 'theme', [['auto', t('auto')], ['light', t('light')], ['dark', t('dark')]], applyTheme),
      check('material', 'material', applyTheme),
      el('p', { className: 'muted', textContent: t('material_note') }),
      el('h3', { textContent: 'GPS' }),
      number('accuracy', 'accuracy', 1, 1000),
      number('altitude', 'altitude', -500, 20000),
      number('interval', 'interval', 100, 10000),
      number('jitter', 'jitter', 0, 500),
      el('h3', { textContent: t('movement') }),
      number('joystickSpeed', 'joy_speed', 1, 1000),
      el('h3', { textContent: t('app') }),
      check('autostart', 'autostart', () => {}),
      el('button', { className: 'tonal wide', textContent: t('setup'), onclick: showSetup }));
  }

  // ---------- кнопки ----------
  function setSpeed(v) {
    if (!Number.isFinite(v) || v <= 0) { $('speed').value = settings.speed; return; }
    settings.speed = Math.max(0.1, Math.min(3000, v));
    $('speed').value = settings.speed;
    write('settings', settings);
    native.speed(settings.speed / 3.6);
    render();
  }

  $('search').onsubmit = search;
  $('openSaved').onclick = showSaved;
  $('openSettings').onclick = showSettings;
  $('sheetClose').onclick = closeSheet;
  $('sheet').onclick = e => { if (e.target === $('sheet')) closeSheet(); };
  document.querySelectorAll('#modeSwitch button').forEach(b => b.onclick = () => {
    mode = b.dataset.mode;
    render();
    persist();
  });
  document.querySelectorAll('#speeds button').forEach(b => b.onclick = () => setSpeed(+b.dataset.speed));
  $('speed').value = settings.speed;
  $('speed').onchange = () => setSpeed(parseFloat($('speed').value));
  $('repeat').value = settings.repeat;
  $('repeat').onchange = () => { settings.repeat = +$('repeat').value; write('settings', settings); };
  $('undo').onclick = () => { route.pop(); render(); persist(); };
  $('clear').onclick = () => { route = []; render(); persist(); };
  $('toggle').onclick = () => {
    if (live.running) native.stop();
    else if (!started) launch();
    persist();
  };
  $('teleport').onclick = launch;
  $('pause').onclick = () => native.pause();
  $('joystick').onclick = () => live.running ? native.joystick() : toast(t('start_first'));
  $('layer').onclick = () => {
    settings.satellite = !settings.satellite;
    map.removeLayer(settings.satellite ? streets : satellite);
    map.addLayer(settings.satellite ? satellite : streets);
    write('settings', settings);
  };
  $('center').onclick = () => {
    const target = live.running ? [live.lat, live.lng] : mode === 'route' && route.length ? route[0] : point;
    map.setView(target, Math.max(map.getZoom(), 15));
  };
  $('warning').onclick = showSetup;
  $('addFavorite').onclick = () => {
    if (mode === 'route' && route.length < 2) return toast(t('need_route'));
    const points = mode === 'route' ? route.slice() : [point];
    askName(mode === 'route' ? t('fav_route') + distanceText(routeLength()) : coords(point), name => {
      favorites.unshift({ name, points });
      write('favorites', favorites);
      closeSheet();
      toast(t('added'));
    });
  };
  $('share').onclick = () => {
    const p = live.running ? [live.lat, live.lng] : mode === 'route' && route.length ? route[0] : point;
    native.share(coords(p) + '\nhttps://www.openstreetmap.org/?mlat=' + p[0] + '&mlon=' + p[1] + '#map=16/' + p[0] + '/' + p[1]);
  };

  function refresh() {
    applyTheme();
    $('warning').hidden = native.canMock();
    poll();
  }

  applyLanguage();
  refresh();
  render();
  setInterval(poll, 500);

  return {
    goTo, imported, refresh,
    back() {
      if ($('sheet').hidden) return false;
      closeSheet();
      return true;
    }
  };
})();
