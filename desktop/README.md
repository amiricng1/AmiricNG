# AmiricNG – Windows

Electron app (Xray-core + sing-box). Built by `.github/workflows/build-windows.yml`:

- `AmiricNG-Setup-<version>.exe` – installer
- `AmiricNG-Portable-<version>.exe` – single file, no install

Run locally: `npm install && npm run build` (downloads the cores, then packages with electron-builder).

- Modes: system proxy (both cores) and TUN (sing-box, needs administrator)
- **Share VPN**: header button → other devices on the same network use `IP:port` as a manual proxy (Xray: SOCKS5 `port`, HTTP `port+1`; sing-box: one mixed port)
- Cores can be updated from ☰ → Update cores
