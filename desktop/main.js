const { app, BrowserWindow, ipcMain, shell, session } = require('electron');
const path = require('path');
const http = require('http');
const https = require('https');
const fs = require('fs');
const os = require('os');
const { spawn, execFile } = require('child_process');

const USER_AGENT = 'Dalvik/2.1.0 (Linux; U; Android 12; SM-A217F Build/SP1A.210812.016) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/96.0.4664.45 Mobile Safari/537.36';
const TELEGRAM_USERNAME = (process.env.BETA_TELEGRAM || '@johirxofficial').trim();

let mainWindow = null;
let mpvProcess = null;
let mpvTempFiles = [];

function fetchText(url, redirects) {
  const depth = redirects || 0;
  return new Promise((resolve, reject) => {
    if (depth > 6) {
      reject(new Error('Too many redirects'));
      return;
    }
    const lib = url.toLowerCase().startsWith('https') ? https : http;
    const request = lib.get(
      url,
      {
        headers: {
          'User-Agent': USER_AGENT,
          'Accept': '*/*',
          'Cache-Control': 'no-cache, no-store, must-revalidate',
          'Pragma': 'no-cache'
        }
      },
      (response) => {
        const status = response.statusCode || 0;
        if (status >= 300 && status < 400 && response.headers.location) {
          const next = new URL(response.headers.location, url).toString();
          response.resume();
          fetchText(next, depth + 1).then(resolve, reject);
          return;
        }
        if (status !== 200) {
          response.resume();
          reject(new Error('HTTP ' + status));
          return;
        }
        const chunks = [];
        response.on('data', (chunk) => chunks.push(chunk));
        response.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
        response.on('error', reject);
      }
    );

    request.setTimeout(60000, () => request.destroy(new Error('Timeout')));
    request.on('error', reject);
  });
}

ipcMain.handle('fetch-text', async (_event, url) => {
  if (typeof url !== 'string' || !/^https?:\/\//i.test(url)) {
    throw new Error('Invalid URL');
  }
  return fetchText(url);
});

ipcMain.handle('open-external', async (_event, url) => {
  if (typeof url !== 'string' || !/^https?:\/\//i.test(url)) {
    return false;
  }
  await shell.openExternal(url);
  return true;
});

ipcMain.handle('app-version', () => app.getVersion());
ipcMain.handle('support-info', () => ({ telegram: TELEGRAM_USERNAME }));

function mpvExecutable() {
  const packaged = path.join(process.resourcesPath, 'mpv', 'mpv.exe');
  const development = path.join(__dirname, 'bin', 'mpv', 'mpv.exe');
  if (fs.existsSync(packaged)) return packaged;
  if (fs.existsSync(development)) return development;
  return null;
}

function cleanText(value) {
  return String(value == null ? '' : value).replace(/[\r\n]+/g, ' ').trim();
}

function headerValue(headers, name) {
  if (!headers || typeof headers !== 'object') return '';
  const wanted = name.toLowerCase();
  for (const [key, value] of Object.entries(headers)) {
    if (cleanText(key).toLowerCase() === wanted) return cleanText(value);
  }
  return '';
}

function mpvHeaderFields(headers) {
  if (!headers || typeof headers !== 'object') return '';
  const fields = [];
  for (const [rawKey, rawValue] of Object.entries(headers)) {
    const key = cleanText(rawKey);
    const value = cleanText(rawValue);
    if (!key || !value) continue;
    if (key.toLowerCase() === 'user-agent') continue;
    fields.push(key + ': ' + value);
  }
  return fields.join(',');
}

function writeMpvFiles(channels) {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'beta-mpv-'));
  const playlistPath = path.join(directory, 'channels.m3u');
  const inputPath = path.join(directory, 'input.conf');

  const playlist = ['#EXTM3U'];
  channels.forEach((channel) => {
    playlist.push('#EXTINF:-1,' + cleanText(channel.name || 'Channel'));
    playlist.push(cleanText(channel.url));
  });

  const inputConf = [
    'ESC quit',
    'q quit',
    'RIGHT playlist_next',
    'LEFT playlist_prev',
    'PGUP playlist_prev',
    'PGDWN playlist_next',
    'MEDIA_NEXT playlist_next',
    'MEDIA_PREV playlist_prev'
  ].join('\n');

  fs.writeFileSync(playlistPath, playlist.join('\n') + '\n', 'utf8');
  fs.writeFileSync(inputPath, inputConf + '\n', 'utf8');
  return { directory, playlistPath, inputPath };
}

function cleanupMpvFiles() {
  for (const file of mpvTempFiles) {
    try {
      if (fs.existsSync(file)) fs.rmSync(file, { recursive: true, force: true });
    } catch (error) {
      /* ignore */
    }
  }
  mpvTempFiles = [];
}

function stopMpv(notifyRenderer) {
  const child = mpvProcess;
  mpvProcess = null;
  if (child) {
    // Remove listeners first: replacing a running player must not let the old
    // process's exit event close the new player in the renderer.
    try {
      child.removeAllListeners('exit');
      child.removeAllListeners('error');
    } catch (error) {
      /* ignore */
    }
    try {
      child.kill();
    } catch (error) {
      /* ignore */
    }
    if (process.platform === 'win32' && child.pid) {
      // mpv can take a moment to release the fullscreen window on Windows.
      setTimeout(() => {
        try {
          execFile('taskkill', ['/pid', String(child.pid), '/T', '/F'], () => {});
        } catch (error) {
          /* ignore */
        }
      }, 700);
    }
  }
  cleanupMpvFiles();
  if (notifyRenderer && mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('player-exited', { code: 0, signal: null, error: null, stopped: true });
  }
}

function startMpv(payload) {
  const channels = Array.isArray(payload && payload.channels) ? payload.channels : [];
  if (!channels.length) throw new Error('No channels are available for the native player.');
  const executable = mpvExecutable();
  if (!executable) {
    throw new Error('The native player is not installed. Reinstall beta or run npm run fetch-mpv.');
  }

  stopMpv(false);
  const startIndex = Math.max(0, Math.min(channels.length - 1, Number(payload.index) || 0));
  const files = writeMpvFiles(channels);
  mpvTempFiles = [files.directory];
  const current = channels[startIndex] || {};
  const currentHeaders = current.headers || {};
  const userAgent = headerValue(currentHeaders, 'User-Agent') || USER_AGENT;
  const extraHeaders = mpvHeaderFields(currentHeaders);

  const args = [
    '--no-config',
    '--force-window=yes',
    '--fs',
    '--ontop',
    '--no-border',
    '--osc=yes',
    '--input-default-bindings=yes',
    '--input-conf=' + files.inputPath,
    '--playlist=' + files.playlistPath,
    '--playlist-start=' + startIndex,
    '--user-agent=' + userAgent,
    '--hwdec=auto-safe',
    '--cache=yes',
    '--demuxer-max-bytes=150MiB',
    '--demuxer-max-back-bytes=75MiB',
    '--title=beta native player',
    '--keep-open=no',
    '--osd-level=1'
  ];
  if (extraHeaders) {
    args.push('--http-header-fields=' + extraHeaders);
  }

  const child = spawn(executable, args, {
    stdio: 'ignore',
    windowsHide: false
  });
  mpvProcess = child;

  child.on('error', (error) => {
    if (mpvProcess === child) mpvProcess = null;
    cleanupMpvFiles();
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('player-exited', {
        code: null,
        signal: null,
        error: error && error.message ? error.message : 'The native player could not start.'
      });
    }
  });

  child.on('exit', (code, signal) => {
    if (mpvProcess === child) mpvProcess = null;
    cleanupMpvFiles();
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('player-exited', { code, signal, error: null });
    }
  });

  return { ok: true };
}

ipcMain.handle('player-start', async (_event, payload) => {
  try {
    return startMpv(payload);
  } catch (error) {
    throw new Error(error && error.message ? error.message : 'The native player could not start.');
  }
});

ipcMain.handle('player-stop', () => {
  stopMpv(false);
  return { ok: true };
});

function createWindow() {
  const window = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 560,
    backgroundColor: '#070B10',
    title: 'beta — watch live',
    icon: path.join(__dirname, 'assets', 'icon.png'),
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      // The renderer only talks to the catalog. Streams are played by native mpv.
      webSecurity: false,
      allowRunningInsecureContent: true
    }
  });

  mainWindow = window;
  window.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  window.webContents.setUserAgent(USER_AGENT);
  window.webContents.setWindowOpenHandler(({ url }) => {
    shell.openExternal(url);
    return { action: 'deny' };
  });
  window.on('closed', () => {
    if (mainWindow === window) mainWindow = null;
    stopMpv(false);
  });
}

app.whenReady().then(() => {
  // Keep catalog requests on the same Dalvik user agent as Android.
  session.defaultSession.setUserAgent(USER_AGENT);
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on('before-quit', () => stopMpv(false));

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
