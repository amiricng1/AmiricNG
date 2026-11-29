const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('api', {
  call: async (ch, ...a) => {
    const r = await ipcRenderer.invoke(ch, ...a);
    if (!r.ok) throw new Error(r.error);
    return r.data;
  },
  on: (ch, fn) => ipcRenderer.on(ch, (_, d) => fn(d)),
});
