'use strict';

/* beta — Windows desktop client (Electron renderer). */

const DEFAULT_API = 'https://raw.githubusercontent.com/johirxofficial/beta/main/docs/api/categories.json';
const PROJECT_URL = 'https://github.com/johirxofficial/beta';
const GITHUB_RELEASE_API = 'https://api.github.com/repos/johirxofficial/beta/releases/latest';

const GRADIENTS = [
  ['#0E7490', '#0B3C47'],
  ['#1D4ED8', '#0B2C4A'],
  ['#7C3AED', '#2A1152'],
  ['#BE123C', '#3B0A18'],
  ['#047857', '#052E24'],
  ['#B45309', '#3A2205'],
  ['#0F766E', '#062E2B'],
  ['#4338CA', '#141046'],
  ['#0369A1', '#082F49'],
  ['#9D174D', '#3B0720'],
];

const state = {
  apiUrl: localStorage.getItem('beta.apiUrl') || DEFAULT_API,
  categories: [],
  notices: [],
  update: null,
  favorites: [],
  category: null,
  channels: [],
  groups: [],
  activeGroup: null,
  query: '',
  current: null,
  columns: Number(localStorage.getItem('beta.columns') || '0') || 0,
  homeLayout: localStorage.getItem('beta.homeLayout') || 'grid',
  channelLayout: localStorage.getItem('beta.channelLayout') || 'list',
  channelColumns: Number(localStorage.getItem('beta.channelColumns') || '2') || 2,
  supportTelegram: '@johirxofficial',
  nativeActive: false,
  releaseChecking: false,
  updatePrompted: null,
  updateDismissed: null,
  appVersion: '5.3.1',
  versionCode: 531,
};

/* ---------------------------------------------------------------- helpers */

const $ = (id) => document.getElementById(id);

function escapeHtml(value) {
  return String(value == null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function stripBom(text) {
  return String(text || '').replace(/^\uFEFF/, '');
}

function isStreamUrl(url) {
  return typeof url === 'string' && /^https?:\/\//i.test(url.trim());
}

function prettyName(url) {
  try {
    const parsed = new URL(url);
    const parts = parsed.pathname.split('/').filter(Boolean);
    const last = parts.length ? parts[parts.length - 1] : parsed.hostname;
    return decodeURIComponent(last).replace(/\.(m3u8|m3u|ts|mp4|flv)$/i, '').replace(/[_-]+/g, ' ') || parsed.hostname;
  } catch (error) {
    return 'Channel';
  }
}

function letter(name) {
  const trimmed = String(name || '').trim();
  return trimmed ? trimmed.charAt(0).toUpperCase() : '?';
}

function qualityOf(name) {
  const match = /\((\d{3,4}p)\)/i.exec(String(name || ''));
  return match ? match[1] : null;
}

function displayName(name) {
  return String(name || '').replace(/\s*\(\d{3,4}p\)/gi, '').trim() || String(name || '');
}

function formatCount(value) {
  const number = Number(value) || 0;
  if (number >= 10000) return Math.round(number / 1000) + 'k';
  if (number >= 1000) return (number / 1000).toFixed(1).replace(/\.0$/, '') + 'k';
  return String(number);
}

function slugify(value) {
  return String(value || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
}

function firstString(object, keys) {
  for (const key of keys) {
    if (object && object[key] != null) {
      const value = object[key];
      if (typeof value === 'string' && value.trim()) return value.trim();
      if (typeof value === 'number') return String(value);
    }
  }
  return null;
}

function messageFor(error) {
  const text = String((error && error.message) || error || 'Unknown error');
  if (/invalid url/i.test(text)) return 'The data service address is not valid.';
  if (/timeout/i.test(text)) return 'The data service took too long to respond.';
  const http = /HTTP\s+(\d+)/i.exec(text);
  if (http) return 'The data service answered with HTTP ' + http[1] + '.';
  if (/ENOTFOUND|ECONNREFUSED|EAI_AGAIN|ETIMEDOUT|network|fetch failed/i.test(text)) {
    return 'The data service could not be reached. Check your internet connection.';
  }
  return 'The data service is unavailable.';
}

async function fetchText(url) {
  if (window.betaapi && typeof window.betaapi.fetchText === 'function') {
    return window.betaapi.fetchText(url);
  }
  const response = await fetch(url, { cache: 'no-store' });
  if (!response.ok) throw new Error('HTTP ' + response.status);
  return response.text();
}

function openExternal(url) {
  if (window.betaapi && typeof window.betaapi.openExternal === 'function') {
    return window.betaapi.openExternal(url);
  }
  window.open(url, '_blank', 'noopener');
  return Promise.resolve(true);
}

function normalizeVersion(value) {
  return String(value || '').trim().replace(/^v/i, '');
}

function normalizeTelegram(value) {
  const handle = String(value || '')
    .trim()
    .replace(/^https?:\/\/t\.me\//i, '')
    .replace(/^t\.me\//i, '')
    .replace(/^@+/, '');
  return handle ? '@' + handle : '';
}

function telegramUrl(value) {
  const handle = normalizeTelegram(value).replace(/^@/, '');
  return handle ? 'https://t.me/' + handle : PROJECT_URL;
}

function openTelegram() {
  openExternal(telegramUrl(state.supportTelegram));
}

function versionNewer(left, right) {
  const a = normalizeVersion(left).split(/[.+-]/).map((part) => parseInt(part, 10) || 0);
  const b = normalizeVersion(right).split(/[.+-]/).map((part) => parseInt(part, 10) || 0);
  const length = Math.max(a.length, b.length);
  for (let index = 0; index < length; index += 1) {
    const first = a[index] || 0;
    const second = b[index] || 0;
    if (first !== second) return first > second;
  }
  return false;
}

function updateAvailable(update) {
  if (!update) return false;
  const code = Number(update.version_code || update.versionCode || 0) || 0;
  const currentCode = Number(state.versionCode || 0) || 0;
  if (code > 0 && currentCode > 0 && code > currentCode) return true;
  const latest = normalizeVersion(update.latest_version || update.version_name || update.version);
  return Boolean(latest) && versionNewer(latest, state.appVersion);
}

function preferredUpdate(current, candidate) {
  if (!candidate) return current;
  if (!current) return candidate;
  const currentVersion = normalizeVersion(current.latest_version || current.version_name || current.version);
  const candidateVersion = normalizeVersion(candidate.latest_version || candidate.version_name || candidate.version);
  if (versionNewer(candidateVersion, currentVersion)) return candidate;
  const currentCode = Number(current.version_code || current.versionCode || 0) || 0;
  const candidateCode = Number(candidate.version_code || candidate.versionCode || 0) || 0;
  return candidateCode > currentCode ? candidate : current;
}

/* --------------------------------------------------------------- parsing */

function collectNotices(data) {
  const raw = data.notices || data.notice || data.announcements || data.messages || data.alerts || data.news;
  if (!Array.isArray(raw)) return [];
  return raw
    .map((item) => {
      if (typeof item === 'string') return item.trim();
      if (item && typeof item === 'object') {
        return firstString(item, ['text', 'message', 'notice', 'title', 'body']) || '';
      }
      return '';
    })
    .filter((item) => item.length > 0);
}

function normalizeChannel(raw) {
  if (typeof raw === 'string') {
    if (!isStreamUrl(raw)) return null;
    const name = prettyName(raw);
    return { name, url: raw.trim(), logo: null, group: null, headers: {}, quality: qualityOf(name) };
  }
  if (!raw || typeof raw !== 'object') return null;
  const url = firstString(raw, ['url', 'stream', 'stream_url', 'streamUrl', 'link', 'file', 'src']);
  if (!isStreamUrl(url)) return null;
  const name = firstString(raw, ['name', 'title', 'channel', 'channel_name', 'tvg_name', 'tvg-name']) || prettyName(url);
  return {
    name,
    url: url.trim(),
    logo: firstString(raw, ['logo', 'tvg_logo', 'tvg-logo', 'icon', 'image']),
    group: firstString(raw, ['group', 'group_title', 'group-title', 'category', 'genre']),
    headers: buildHeaders(raw),
    quality: qualityOf(name),
  };
}

function buildHeaders(raw) {
  const headers = {};
  const referer = firstString(raw, ['referer', 'referrer', 'http_referer', 'http-referrer']);
  const userAgent = firstString(raw, ['user_agent', 'user-agent', 'http_user_agent']);
  const cookie = firstString(raw, ['cookie', 'http_cookie']);
  const origin = firstString(raw, ['origin']);
  if (referer) headers.Referer = referer;
  if (userAgent) headers['User-Agent'] = userAgent;
  if (cookie) headers.Cookie = cookie;
  if (origin) headers.Origin = origin;
  return headers;
}

function normalizeCategory(raw, index) {
  if (!raw || typeof raw !== 'object') return null;
  const name = firstString(raw, ['name', 'title', 'category', 'category_name']) || 'Category ' + (index + 1);
  const source = raw.source && typeof raw.source === 'object' ? raw.source : null;
  const playlist = firstString(
    raw,
    ['playlist_url', 'playlist', 'm3u', 'm3u_url', 'm3u8', 'url', 'link', 'file', 'endpoint', 'channels_url', 'stream_url']
  ) || (source
    ? firstString(source, ['playlist_url', 'playlist', 'm3u', 'm3u_url', 'm3u8', 'url', 'link', 'file', 'endpoint'])
    : null);
  const inlineList = raw.channels || raw.items || (source && (source.channels || source.items));
  const channels = Array.isArray(inlineList)
    ? inlineList.map((item) => normalizeChannel(item)).filter(Boolean)
    : [];
  const hint = Number(raw.channels_count || raw.channel_count || raw.count || (source && source.count)) || 0;
  return {
    id: firstString(raw, ['id', 'slug', 'key']) || slugify(name) + '_' + index,
    name,
    logo: firstString(raw, ['logo', 'icon', 'image', 'flag', 'thumbnail']),
    playlistUrl: isStreamUrl(playlist) ? playlist.trim() : null,
    channels,
    count: hint > 0 ? hint : channels.length || null,
    type: firstString(raw, ['type', 'kind', 'genre']),
  };
}

function parseCatalog(text) {
  const data = JSON.parse(stripBom(text));
  if (Array.isArray(data)) {
    return {
      categories: data.map((item, index) => normalizeCategory(item, index)).filter(Boolean),
      notices: [],
      update: null,
      supportTelegram: null,
    };
  }
  const catalog = data.catalog && typeof data.catalog === 'object' && !Array.isArray(data.catalog)
    ? data.catalog
    : data;
  const list = Array.isArray(catalog.categories) ? catalog.categories : [];
  const support = data.support && typeof data.support === 'object'
    ? data.support
    : data.contact && typeof data.contact === 'object'
      ? data.contact
      : null;
  return {
    categories: list.map((item, index) => normalizeCategory(item, index)).filter(Boolean),
    notices: collectNotices(data),
    update: data.update || data.app_update || data.appUpdate || catalog.update || null,
    supportTelegram: normalizeTelegram(
      (support && (support.telegram || support.telegram_username || support.tg)) ||
      data.telegram ||
      data.telegram_username ||
      ''
    ) || null,
  };
}

function looksLikeM3u(text) {
  const head = stripBom(text).slice(0, 65536).toLowerCase();
  return head.indexOf('#extm3u') >= 0 || head.indexOf('#extinf') >= 0;
}

function resolveStreamUrl(value, baseUrl) {
  const text = String(value || '').trim();
  if (!text) return null;
  if (isStreamUrl(text)) return text;
  if (!baseUrl) return null;
  try {
    const resolved = new URL(text, baseUrl).toString();
    return isStreamUrl(resolved) ? resolved : null;
  } catch (error) {
    return null;
  }
}

function parseM3u(text, baseUrl) {
  const lines = stripBom(text).split(/\r?\n/);
  const seen = new Set();
  const channels = [];
  let pending = null;
  let headers = {};

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) continue;

    if (/^#EXTINF/i.test(line)) {
      const quoted = {};
      const bare = {};
      let match;
      const quotedRegex = /([A-Za-z0-9_-]+)="([^"]*)"/g;
      while ((match = quotedRegex.exec(line)) !== null) quoted[match[1].toLowerCase()] = match[2];
      const bareRegex = /([A-Za-z0-9_-]+)=([^\s,"]+)/g;
      while ((match = bareRegex.exec(line)) !== null) bare[match[1].toLowerCase()] = match[2];
      const attributes = Object.assign({}, bare, quoted);
      const name = line.substring(line.lastIndexOf(',') + 1).trim();
      pending = {
        name: name || attributes['tvg-name'] || null,
        logo: attributes['tvg-logo'] || attributes.logo || null,
        group: attributes['group-title'] || attributes.group || null,
      };
      continue;
    }

    if (/^#EXTGRP:/i.test(line)) {
      pending = pending || {};
      pending.group = line.substring('#EXTGRP:'.length).trim() || null;
      continue;
    }

    if (/^#EXTVLCOPT:/i.test(line)) {
      const option = line.substring('#EXTVLCOPT:'.length);
      const eq = option.indexOf('=');
      if (eq > 0) {
        const key = option.substring(0, eq).trim().toLowerCase();
        const value = option.substring(eq + 1).trim();
        if (key === 'http-referrer' || key === 'http-referer') headers.Referer = value;
        if (key === 'http-user-agent') headers['User-Agent'] = value;
        if (key === 'http-cookie') headers.Cookie = value;
        if (key === 'http-origin') headers.Origin = value;
      }
      continue;
    }

    if (/^#KODIPROP:/i.test(line)) {
      const option = line.substring('#KODIPROP:'.length);
      const eq = option.indexOf('=');
      if (eq > 0 && option.substring(0, eq).toLowerCase().indexOf('stream_headers') >= 0) {
        option.substring(eq + 1).split('&').forEach((pair) => {
          const name = pair.substring(0, pair.indexOf('=')).trim();
          const value = pair.substring(pair.indexOf('=') + 1).trim();
          if (name && value) headers[name] = value;
        });
      }
      continue;
    }

    if (line.charAt(0) === '#') continue;
    const url = resolveStreamUrl(line.split('#')[0], baseUrl);
    if (!url || seen.has(url)) {
      pending = null;
      headers = {};
      continue;
    }
    seen.add(url);
    const name = (pending && pending.name) || prettyName(url);
    channels.push({
      name,
      url,
      logo: pending && pending.logo ? pending.logo : null,
      group: pending && pending.group ? pending.group : null,
      headers: Object.assign({}, headers),
      quality: qualityOf(name),
    });
    pending = null;
    headers = {};
  }

  return channels;
}

function parseChannelJson(text) {
  const data = JSON.parse(stripBom(text));
  const source = !Array.isArray(data) && data && data.source && typeof data.source === 'object'
    ? data.source
    : null;
  const list = Array.isArray(data)
    ? data
    : Array.isArray(data.channels)
      ? data.channels
      : Array.isArray(data.items)
        ? data.items
        : source && Array.isArray(source.channels)
          ? source.channels
          : [];
  return list.map((item) => normalizeChannel(item)).filter(Boolean);
}

/* ---------------------------------------------------------------- rendering */

function renderTicker() {
  const ticker = $('ticker');
  const track = $('ticker-track');
  if (!state.notices.length) {
    ticker.classList.add('hidden');
    track.innerHTML = '';
    return;
  }
  ticker.classList.remove('hidden');
  const text = state.notices.join('        \u2022        ');
  const span = '<span>' + escapeHtml(text) + '</span>';
  track.innerHTML = span + span;
  track.style.animationDuration = Math.max(24, Math.round(text.length * 0.36)) + 's';
}

function renderFooter() {
  $('foot-version').textContent = 'beta desktop v' + state.appVersion;
  $('foot-host').textContent = 'Private data service \u00b7 no cache, always fresh';
}

function applyLayout() {
  const grid = $('category-grid');
  const listMode = state.homeLayout === 'list';
  grid.classList.toggle('layout-list', listMode);
  if (listMode) {
    grid.style.gridTemplateColumns = '1fr';
  } else if (state.columns >= 2 && state.columns <= 6) {
    grid.style.gridTemplateColumns = 'repeat(' + state.columns + ', minmax(0, 1fr))';
  } else {
    grid.style.gridTemplateColumns = '';
  }

  const list = $('channel-list');
  if (list) {
    const channelGrid = state.channelLayout === 'grid';
    list.classList.toggle('grid-mode', channelGrid);
    list.style.setProperty('--channel-columns', String(Math.min(4, Math.max(2, state.channelColumns || 2))));
  }

  const select = $('grid-select');
  if (select) select.value = String(state.columns);
  const homeSelect = $('home-layout-select');
  if (homeSelect) homeSelect.value = listMode ? 'list' : 'grid';
  const channelSelect = $('channel-layout-select');
  if (channelSelect) channelSelect.value = state.channelLayout === 'grid' ? 'grid' : 'list';
  const channelColumns = $('channel-columns-select');
  if (channelColumns) channelColumns.value = String(Math.min(4, Math.max(2, state.channelColumns || 2)));
}

function renderCategories() {
  const grid = $('category-grid');
  grid.innerHTML = state.categories
    .map((category, index) => {
      const gradient = GRADIENTS[index % GRADIENTS.length];
      const logo = category.logo
        ? '<img class="flag" src="' + escapeHtml(category.logo) + '" alt="" loading="lazy" onerror="this.remove()">'
        : '<span class="watermark">' + escapeHtml(letter(category.name)) + '</span>';
      const meta = [];
      if (category.count) meta.push(formatCount(category.count) + ' ch');
      if (category.type) meta.push(category.type);
      const metaHtml = meta.map((item) => '<span>' + escapeHtml(item) + '</span>').join('');
      return (
        '<button class="card" data-index="' + index + '" style="background:linear-gradient(135deg,' +
        gradient[0] + ',' + gradient[1] + ')">' +
        logo +
        '<h4>' + escapeHtml(category.name) + '</h4>' +
        '<div class="meta">' + metaHtml + '</div>' +
        '</button>'
      );
    })
    .join('');

  grid.querySelectorAll('.card').forEach((card) => {
    card.addEventListener('click', () => {
      const category = state.categories[Number(card.dataset.index)];
      if (category) openCategory(category);
    });
  });

  $('category-count').textContent = state.categories.length + ' total';
  applyLayout();
}

function renderFavorites() {
  const block = $('favorites-block');
  const row = $('favorites-row');
  if (!state.favorites.length) {
    block.classList.add('hidden');
    row.innerHTML = '';
    return;
  }
  block.classList.remove('hidden');
  $('favorites-count').textContent = state.favorites.length + ' saved';
  row.innerHTML = state.favorites
    .map((channel, index) => {
      return (
        '<button class="mini" data-fav-index="' + index + '">' +
        '<span class="letter">' + escapeHtml(letter(channel.name)) + '</span>' +
        '<span style="min-width:0">' +
        '<span class="name" style="display:block">' + escapeHtml(channel.name) + '</span>' +
        '<span class="sub" style="display:block">' + escapeHtml(channel.group || 'Live TV') + '</span>' +
        '</span></button>'
      );
    })
    .join('');

  row.querySelectorAll('.mini').forEach((button) => {
    button.addEventListener('click', () => {
      const channel = state.favorites[Number(button.dataset.favIndex)];
      if (channel) playChannel(channel);
    });
  });
}

function channelRow(channel) {
  const favorite = state.favorites.some((item) => item.url === channel.url);
  const logo = channel.logo
    ? '<img class="logo" src="' + escapeHtml(channel.logo) + '" alt="" loading="lazy" onerror="this.remove()">'
    : '<div class="letter">' + escapeHtml(letter(channel.name)) + '</div>';
  const sub = channel.group || 'Live TV';
  return (
    '<button class="channel" data-url="' + escapeHtml(channel.url) + '">' +
    logo +
    '<span class="info">' +
    '<span class="title" style="display:block">' + escapeHtml(channel.name) + '</span>' +
    '<span class="sub" style="display:block">' + escapeHtml(sub) + '</span>' +
    '</span>' +
    '<span class="star' + (favorite ? ' on' : '') + '">\u2605</span>' +
    '</button>'
  );
}

function renderGroups() {
  const container = $('groups');
  const counts = new Map();
  for (const channel of state.channels) {
    const group = channel.group || 'Other';
    counts.set(group, (counts.get(group) || 0) + 1);
  }
  const groups = Array.from(counts.entries()).sort((a, b) => b[1] - a[1]);
  container.innerHTML =
    '<button class="chip' + (state.activeGroup ? '' : ' active') + '" data-group="">All (' + state.channels.length + ')</button>' +
    groups
      .map(([group, count]) => {
        return (
          '<button class="chip' + (state.activeGroup === group ? ' active' : '') + '" data-group="' +
          escapeHtml(group) + '">' + escapeHtml(group) + ' (' + count + ')</button>'
        );
      })
      .join('');

  container.querySelectorAll('.chip').forEach((chip) => {
    chip.addEventListener('click', () => {
      state.activeGroup = chip.dataset.group || null;
      container.querySelectorAll('.chip').forEach((item) => item.classList.remove('active'));
      chip.classList.add('active');
      renderChannelList();
    });
  });
}

function renderChannelList() {
  const container = $('channel-list');
  const query = state.query.trim().toLowerCase();
  const filtered = state.channels.filter((channel) => {
    if (state.activeGroup && (channel.group || 'Other') !== state.activeGroup) return false;
    if (!query) return true;
    return (channel.name + ' ' + (channel.group || '')).toLowerCase().indexOf(query) >= 0;
  });

  if (!filtered.length) {
    container.innerHTML = '<p class="muted" style="padding:20px 4px">No channel matches your search.</p>';
    return;
  }

  const groups = new Map();
  for (const channel of filtered) {
    const group = channel.group || 'Other';
    if (!groups.has(group)) groups.set(group, []);
    groups.get(group).push(channel);
  }

  let html = '';
  groups.forEach((items, group) => {
    html += '<div class="group-head"><span>' + escapeHtml(group) + '</span><span>' + items.length + '</span></div>';
    for (const channel of items) html += channelRow(channel);
  });
  container.innerHTML = html;

  container.querySelectorAll('.channel').forEach((row) => {
    row.addEventListener('click', (event) => {
      if (event.target.closest('.star')) return;
      const channel = state.channels.find((item) => item.url === row.dataset.url);
      if (channel) playChannel(channel);
    });
  });
  container.querySelectorAll('.star').forEach((star) => {
    star.addEventListener('click', (event) => {
      event.stopPropagation();
      const row = star.closest('.channel');
      const channel = row ? state.channels.find((item) => item.url === row.dataset.url) : null;
      if (channel) toggleFavorite(channel);
    });
  });
  applyLayout();
}

/* ---------------------------------------------------------------- actions */

async function loadCatalog() {
  hideConnectionDialog();
  $('category-count').textContent = 'Loading\u2026';
  $('category-grid').innerHTML = '';

  try {
    const text = await fetchText(state.apiUrl);
    const catalog = parseCatalog(text);
    if (!catalog.categories.length) throw new Error('The API returned no categories.');

    state.categories = catalog.categories;
    state.notices = catalog.notices;
    state.update = preferredUpdate(state.update, catalog.update);
    if (catalog.supportTelegram) state.supportTelegram = catalog.supportTelegram;

    renderTicker();
    renderFooter();
    renderCategories();
    renderFavorites();
    renderSettings();
    maybePromptUpdate();
  } catch (error) {
    const message = messageFor(error);
    $('category-count').textContent = 'Unavailable';
    showConnectionDialog(message);
  } finally {
    checkGitHubRelease();
  }
}

async function openCategory(category) {
  state.category = category;
  state.query = '';
  state.activeGroup = null;
  state.channels = [];
  $('search').value = '';
  $('channels-title').textContent = category.name;
  $('channels-meta').textContent = 'Loading channels\u2026';
  $('groups').innerHTML = '';
  $('channel-list').innerHTML = '<p class="muted" style="padding:20px 4px">Loading channels\u2026</p>';
  showView('channels');

  try {
    const channels = category.channels.length ? category.channels : await fetchCategoryChannels(category);
    state.channels = channels;
    const groups = new Set(channels.map((channel) => channel.group || 'Other'));
    $('channels-meta').textContent = channels.length + ' channels \u00b7 ' + groups.size + ' groups';
    renderGroups();
    renderChannelList();
  } catch (error) {
    $('channels-meta').textContent = 'Could not load channels';
    const help = state.supportTelegram
      ? '<p class="muted small">Urgent help: Telegram ' + escapeHtml(state.supportTelegram) + '</p>' +
        '<button class="ghost" id="btn-channels-telegram">Telegram help</button>'
      : '';
    $('channel-list').innerHTML =
      '<div style="padding:22px 4px">' +
      '<p class="muted">' + escapeHtml(messageFor(error)) + '</p>' +
      '<button class="primary" id="btn-channels-retry">Retry</button>' +
      help +
      '</div>';
    const retry = $('btn-channels-retry');
    if (retry) retry.addEventListener('click', () => openCategory(category));
    const telegram = $('btn-channels-telegram');
    if (telegram) telegram.addEventListener('click', openTelegram);
  }
}

async function fetchCategoryChannels(category) {
  if (!category.playlistUrl) throw new Error('This category has no playlist URL.');
  const text = await fetchText(category.playlistUrl);
  let channels = [];
  if (looksLikeM3u(text)) {
    channels = parseM3u(text, category.playlistUrl);
  } else {
    try {
      channels = parseChannelJson(text);
    } catch (error) {
      channels = [];
    }
    // Plain URL lists and unusual server wrappers are valid too. Detect by content,
    // never by the .m3u / .php / extension-less suffix of the endpoint.
    if (!channels.length) channels = parseM3u(text, category.playlistUrl);
  }
  if (!channels.length) throw new Error('No playable channels found in this playlist.');
  return channels;
}

function toggleFavorite(channel) {
  const index = state.favorites.findIndex((item) => item.url === channel.url);
  if (index >= 0) {
    state.favorites.splice(index, 1);
  } else {
    state.favorites.unshift({
      name: channel.name,
      url: channel.url,
      logo: channel.logo || null,
      group: channel.group || null,
      quality: channel.quality || null,
      headers: channel.headers || {},
    });
  }
  localStorage.setItem('beta.favorites', JSON.stringify(state.favorites));
  renderFavorites();
  if (state.channels.length) renderChannelList();
}

/* ---------------------------------------------------------------- playback */

function showPlayerError(message) {
  const text = String(message || 'The native player could not start.');
  $('player-error-text').textContent =
    text + (state.supportTelegram ? '\n\nUrgent help: Telegram ' + state.supportTelegram : '');
  $('player-error').classList.remove('hidden');
}

function stopNativePlayer() {
  state.nativeActive = false;
  if (window.betaapi && typeof window.betaapi.playerStop === 'function') {
    window.betaapi.playerStop().catch(() => {});
  }
}

function playerChannelSource() {
  if (state.category) return state.channels;
  const list = state.favorites.slice();
  if (state.current && !list.some((item) => item.url === state.current.url)) {
    list.unshift(state.current);
  }
  return list;
}

function nativePayload(channel) {
  const list = playerChannelSource();
  const found = list.findIndex((item) => item.url === channel.url);
  return {
    index: found >= 0 ? found : 0,
    channels: list.map((item) => ({
      name: item.name,
      url: item.url,
      headers: item.headers || {},
    })),
  };
}

function startNativePlayback(channel) {
  $('player-error').classList.add('hidden');
  if (!window.betaapi || typeof window.betaapi.playerStart !== 'function') {
    state.nativeActive = false;
    showPlayerError('The native player bridge is unavailable. Please reinstall beta.');
    return;
  }
  state.nativeActive = true;
  window.betaapi.playerStart(nativePayload(channel)).catch((error) => {
    state.nativeActive = false;
    showPlayerError(error && error.message ? error.message : 'The native player could not start.');
  });
}

function playChannel(channel) {
  if (!channel) return;
  state.current = channel;
  $('player-title').textContent = displayName(channel.name);
  $('player-sub').textContent = channel.group || 'Live TV';
  $('player-error').classList.add('hidden');
  showView('player');
  startNativePlayback(channel);
}

function closePlayer() {
  stopNativePlayer();
  state.current = null;
  showView(state.category ? 'channels' : 'home');
}

function handlePlayerExited(payload) {
  const wasActive = state.nativeActive;
  state.nativeActive = false;
  if (payload && payload.stopped) return;
  if (!wasActive) return;
  if (payload && payload.error) {
    showPlayerError(payload.error);
    return;
  }
  if (payload && payload.code && payload.code !== 0) {
    showPlayerError('The native player closed with an error. Try another channel.');
    return;
  }
  state.current = null;
  showView(state.category ? 'channels' : 'home');
}

/* ---------------------------------------------------------------- settings */

function renderSettings() {
  const update = state.update || {};
  const latest = normalizeVersion(update.latest_version || update.version_name || update.version);
  $('current-version').textContent = 'Current v' + state.appVersion;
  $('latest-version').textContent = latest ? 'Latest v' + latest : 'Latest unknown';
  $('update-note').textContent = update.message || update.notes || 'No update information yet.';
  const available = updateAvailable(update);
  $('btn-update').textContent = available ? 'Download update' : 'Open release page';
  $('update-status').textContent = available
    ? 'A newer version is available for Windows.'
    : 'You are on the latest version.';
  $('grid-select').value = String(state.columns);
  $('home-layout-select').value = state.homeLayout === 'list' ? 'list' : 'grid';
  $('channel-layout-select').value = state.channelLayout === 'grid' ? 'grid' : 'list';
  $('channel-columns-select').value = String(Math.min(4, Math.max(2, state.channelColumns || 2)));
  const telegram = normalizeTelegram(state.supportTelegram);
  $('btn-telegram').textContent = telegram ? 'Telegram ' + telegram : 'Telegram support';
}

function openSettings() {
  $('settings-panel').classList.remove('hidden');
  renderSettings();
}

function closeSettings() {
  $('settings-panel').classList.add('hidden');
}

function openUpdatePage() {
  const update = state.update || {};
  openExternal(
    update.desktop_url ||
    update.release_url ||
    update.html_url ||
    update.apk_url ||
    PROJECT_URL + '/releases/latest'
  );
}

/* ------------------------------------------------------------------- dialog */

function showConnectionDialog(message) {
  const help = state.supportTelegram
    ? '\n\nUrgent help: Telegram ' + state.supportTelegram
    : '';
  $('dialog-text').textContent =
    message + '\n\nThe data service did not respond. Reload, check for a new version, or close the app.' + help;
  $('dialog').classList.remove('hidden');
}

function hideConnectionDialog() {
  $('dialog').classList.add('hidden');
}

function showUpdateDialog() {
  const update = state.update || {};
  const latest = normalizeVersion(update.latest_version || update.version_name || update.version);
  const note = update.message || update.notes || '';
  $('update-dialog-text').textContent =
    'A newer beta build is ready' + (latest ? ': v' + latest : '') +
    '.\n\nUpdate now to get the latest fixes and native player improvements.' +
    (note ? '\n\n' + note : '');
  $('update-dialog').classList.remove('hidden');
}

function hideUpdateDialog() {
  $('update-dialog').classList.add('hidden');
}

function maybePromptUpdate() {
  if (!updateAvailable(state.update)) return;
  const latest = normalizeVersion(
    state.update.latest_version || state.update.version_name || state.update.version
  );
  if (!latest) return;
  if (state.updateDismissed === latest || state.updatePrompted === latest) return;
  state.updatePrompted = latest;
  showUpdateDialog();
}

async function checkGitHubRelease() {
  if (state.releaseChecking) return;
  state.releaseChecking = true;
  try {
    const text = await fetchText(GITHUB_RELEASE_API);
    const data = JSON.parse(text);
    const tag = normalizeVersion(data.tag_name);
    if (!tag) return;
    const assets = Array.isArray(data.assets) ? data.assets : [];
    const apk = assets.find((asset) => /\.apk$/i.test(asset.name || '') && /latest/i.test(asset.name || '')) ||
      assets.find((asset) => /\.apk$/i.test(asset.name || ''));
    const release = {
      latest_version: tag,
      version_code: null,
      apk_url: (apk && apk.browser_download_url) ||
        PROJECT_URL + '/releases/latest/download/beta-latest.apk',
      desktop_url: data.html_url || PROJECT_URL + '/releases/latest',
      message: String(data.body || '')
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean)
        .slice(0, 4)
        .join(' '),
    };
    state.update = preferredUpdate(state.update, release);
    renderSettings();
    maybePromptUpdate();
  } catch (error) {
    /* The catalog update block remains the fallback. */
  } finally {
    state.releaseChecking = false;
  }
}

/* --------------------------------------------------------------------- view */

function showView(name) {
  if (name !== 'player' && state.nativeActive) stopNativePlayer();
  $('home-view').classList.toggle('hidden', name !== 'home');
  $('channels-view').classList.toggle('hidden', name !== 'channels');
  $('player-view').classList.toggle('hidden', name !== 'player');
  if (name !== 'home') closeSettings();
}

function goHome() {
  state.category = null;
  state.channels = [];
  state.query = '';
  state.activeGroup = null;
  showView('home');
}

/* --------------------------------------------------------------------- init */

function loadFavorites() {
  try {
    const parsed = JSON.parse(localStorage.getItem('beta.favorites') || '[]');
    return Array.isArray(parsed) ? parsed.filter((item) => item && item.url) : [];
  } catch (error) {
    return [];
  }
}

function init() {
  state.favorites = loadFavorites();

  $('btn-refresh').addEventListener('click', loadCatalog);
  $('btn-settings').addEventListener('click', openSettings);
  $('btn-settings-close').addEventListener('click', closeSettings);
  $('btn-update').addEventListener('click', openUpdatePage);
  $('btn-project').addEventListener('click', () => openExternal(PROJECT_URL));
  $('btn-telegram').addEventListener('click', openTelegram);

  $('btn-back').addEventListener('click', goHome);
  $('btn-channels-refresh').addEventListener('click', () => {
    if (state.category) openCategory(state.category);
  });
  $('search').addEventListener('input', (event) => {
    state.query = event.target.value || '';
    renderChannelList();
  });

  $('btn-player-stop').addEventListener('click', closePlayer);
  $('btn-player-retry').addEventListener('click', () => {
    if (state.current) startNativePlayback(state.current);
  });
  $('btn-player-telegram').addEventListener('click', openTelegram);

  $('grid-select').addEventListener('change', (event) => {
    state.columns = Number(event.target.value) || 0;
    localStorage.setItem('beta.columns', String(state.columns));
    applyLayout();
  });
  $('home-layout-select').addEventListener('change', (event) => {
    state.homeLayout = event.target.value === 'list' ? 'list' : 'grid';
    localStorage.setItem('beta.homeLayout', state.homeLayout);
    applyLayout();
  });
  $('channel-layout-select').addEventListener('change', (event) => {
    state.channelLayout = event.target.value === 'grid' ? 'grid' : 'list';
    localStorage.setItem('beta.channelLayout', state.channelLayout);
    applyLayout();
  });
  $('channel-columns-select').addEventListener('change', (event) => {
    state.channelColumns = Math.min(4, Math.max(2, Number(event.target.value) || 2));
    localStorage.setItem('beta.channelColumns', String(state.channelColumns));
    applyLayout();
  });

  $('btn-dialog-reload').addEventListener('click', () => {
    hideConnectionDialog();
    loadCatalog();
  });
  $('btn-dialog-update').addEventListener('click', () => {
    hideConnectionDialog();
    openSettings();
  });
  $('btn-dialog-telegram').addEventListener('click', openTelegram);
  $('btn-dialog-close').addEventListener('click', () => window.close());

  $('btn-update-now').addEventListener('click', () => {
    hideUpdateDialog();
    openUpdatePage();
  });
  $('btn-update-later').addEventListener('click', () => {
    const latest = normalizeVersion(
      (state.update && (state.update.latest_version || state.update.version_name || state.update.version)) || ''
    );
    if (latest) state.updateDismissed = latest;
    hideUpdateDialog();
  });

  document.addEventListener('keydown', (event) => {
    if (event.key !== 'Escape') return;
    if (!$('update-dialog').classList.contains('hidden')) { hideUpdateDialog(); return; }
    if (!$('dialog').classList.contains('hidden')) { hideConnectionDialog(); return; }
    if (!$('player-view').classList.contains('hidden')) { closePlayer(); return; }
    if (!$('settings-panel').classList.contains('hidden')) { closeSettings(); return; }
    if (!$('channels-view').classList.contains('hidden')) { goHome(); }
  });

  if (window.betaapi && typeof window.betaapi.onPlayerExited === 'function') {
    window.betaapi.onPlayerExited(handlePlayerExited);
  }

  if (window.betaapi && typeof window.betaapi.support === 'function') {
    window.betaapi.support()
      .then((info) => {
        if (info && info.telegram) state.supportTelegram = normalizeTelegram(info.telegram);
        renderSettings();
      })
      .catch(() => { /* keep the built-in handle */ });
  }

  if (window.betaapi && typeof window.betaapi.version === 'function') {
    window.betaapi.version()
      .then((version) => {
        if (version) state.appVersion = normalizeVersion(version);
        $('foot-version').textContent = 'beta desktop v' + state.appVersion;
        renderSettings();
      })
      .catch(() => { /* keep the default version */ });
  }

  renderFavorites();
  loadCatalog();
}

document.addEventListener('DOMContentLoaded', init);
