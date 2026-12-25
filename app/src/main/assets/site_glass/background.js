// The app sends the current theme over this port; pages read it from storage.
function connect() {
  const port = browser.runtime.connectNative("goat_glass");
  port.onMessage.addListener((config) => browser.storage.local.set({ glass: config }));
  port.onDisconnect.addListener(() => setTimeout(connect, 1500));
}
connect();
