const { app, BrowserWindow, shell, Menu } = require('electron');

const { autoUpdater } = require('electron-updater');
const SITE = process.env.WORLDTIMEMAP_URL || 'https://worldatlas-spring.onrender.com';
const START = SITE + '/app/index.html';

function outside(url) {
  if (/^(https|tg):/.test(url)) shell.openExternal(url);
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1200, height: 820, minWidth: 420, minHeight: 600,
    title: 'WorldTimeMap', backgroundColor: '#0b1622',
    webPreferences: { nodeIntegration: false, contextIsolation: true, sandbox: true, backgroundThrottling: false }
  });
  // по этой метке страница понимает, что нужен вход по коду
  win.webContents.setUserAgent(win.webContents.getUserAgent() + ' WorldTimeMapDesktop/1.0');
  win.webContents.setWindowOpenHandler(({ url }) => { outside(url); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (event, url) => {
    if (!url.startsWith(SITE + '/') && !url.startsWith('data:')) { event.preventDefault(); outside(url); }
  });
  // бесплатный сервер просыпается не сразу: повторяем, пока не ответит
  const retry = () => setTimeout(() => { if (!win.isDestroyed()) win.loadURL(START); }, 5000);
  const wait = () => {
    win.loadURL('data:text/html;charset=utf-8,' + encodeURIComponent(
      '<body style="background:#0b1622;color:#9fb3c8;font:16px system-ui;display:grid;place-items:center;height:95vh">Connecting… / Подключаюсь…'));
    retry();
  };
  win.webContents.on('did-fail-load', (e, code, text, url, isMainFrame) => {
    if (isMainFrame && code !== -3 && url.startsWith(SITE)) wait();
  });
  win.webContents.on('did-navigate', (e, url, status) => {
    if (url.startsWith(SITE) && status >= 500) wait();
  });
  win.loadURL(START);
}

// без этого Windows не показывает уведомления приложения
app.setAppUserModelId('io.github.bobrbulba612.worldtimemap');
app.whenReady().then(() => {
  Menu.setApplicationMenu(null);
  createWindow();
  // новая сборка скачивается сама и ставится при закрытии приложения
  if (app.isPackaged) {
    const check = () => autoUpdater.checkForUpdatesAndNotify().catch(() => {});
    autoUpdater.on('error', () => {});
    check();
    setInterval(check, 6 * 60 * 60 * 1000);
  }
});
app.on('window-all-closed', () => app.quit());
