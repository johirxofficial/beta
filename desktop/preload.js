const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('betaapi', {
  fetchText: (url) => ipcRenderer.invoke('fetch-text', url),
  openExternal: (url) => ipcRenderer.invoke('open-external', url),
  version: () => ipcRenderer.invoke('app-version'),
  support: () => ipcRenderer.invoke('support-info'),
  playerStart: (payload) => ipcRenderer.invoke('player-start', payload),
  playerStop: () => ipcRenderer.invoke('player-stop'),
  onPlayerExited: (callback) => {
    if (typeof callback !== 'function') return () => {};
    const listener = (_event, payload) => callback(payload);
    ipcRenderer.on('player-exited', listener);
    return () => ipcRenderer.removeListener('player-exited', listener);
  }
});
