<div align="center">

<img src="store/icon-512.png" width="128" alt="AmiricNG logo">

# AmiricNG

**A clean, fast VPN client for Android and Windows — powered by Xray-core and sing-box.**

[English](#english) · [فارسی](#فارسی)

</div>

---

## English

AmiricNG is a free, open-source proxy client. It does **not** provide any server or subscription — you bring your own configs (VLESS, VMess, Trojan, Shadowsocks, Hysteria2, TUIC, WireGuard…) or a subscription link.

### Features
- Two cores, one tap to switch: **Xray-core** and **sing-box** (the app switches automatically when a server needs the other one)
- Protocols: VLESS / VMess / Trojan / Shadowsocks / SOCKS / HTTP, Hysteria2 / TUIC / WireGuard (sing-box)
- Transports: TCP, WebSocket, gRPC, HTTP, HTTPUpgrade, **XHTTP**, mKCP · Security: TLS, REALITY, **certificate pinning**, ECH, VLESS encryption (ML-KEM)
- Subscriptions with traffic / expiry info and a progress line while updating
- **QR codes:** scan with the camera or from a picture to add servers / subscriptions, and show any server or subscription as a QR code
- **Connect to the best server:** one button tests the current tab and connects to the lowest delay
- TCP ping and real-delay tests, optional **auto ping on start**, sort by delay
- Country flags on every platform (bundled Twemoji images)
- Iran bypass routing, custom direct / proxy / block rules, Fragment, Mux
- **Windows:** system proxy or TUN, **Share VPN** with other devices on your Wi-Fi / hotspot, installer + portable build
- **Android:** VpnService with per-core engine, collapsing header, dark navy theme, Persian / English UI

### Download
Get the latest APK (Android) or installer / portable `.exe` (Windows) from the **[Releases](../../releases)** page.
On Android pick `app-arm64-v8a-release.apk` for almost every modern phone (or `app-universal-release.apk` if unsure).
Windows may show a SmartScreen warning because the app is not code-signed — choose *More info → Run anyway*.

### Build it yourself (GitHub Actions — nothing to install)
1. Fork / push this repository.
2. **Android signing key (once, on your own computer):**
   ```bash
   keytool -genkeypair -v -keystore amiric.jks -alias amiric -keyalg RSA -keysize 4096 -validity 36500
   base64 -w0 amiric.jks > keystore.base64.txt      # macOS: base64 -i amiric.jks
   ```
   Keep `amiric.jks` somewhere safe (never commit it). In *Settings → Secrets and variables → Actions* add
   `KEYSTORE_BASE64` (content of `keystore.base64.txt`), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
   Without them the APK is signed with the debug key (fine for sideloading).
3. Run **Actions → Build Android** and **Actions → Build Windows**, or push a tag like `v1.1.0` to build both and publish a GitHub Release automatically.

Local desktop build: `cd desktop && npm install && npm run build` (Windows).

### Project layout
| Path | What |
|---|---|
| `app/` | Android app (Kotlin, Jetpack Compose, `VpnService`, hev-socks5-tunnel) |
| `desktop/` | Windows app (Electron) |
| `scripts/`, `.github/workflows/` | core download + CI |
| `store/` | store listing, privacy policy, icon |

### Privacy
No analytics, no ads, no account. Configs stay on your device. See [`store/PRIVACY.md`](store/PRIVACY.md).

### Credits & licenses
AmiricNG is released under the **GNU GPL v3** (see [`LICENSE`](LICENSE)). It bundles or uses:
[Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) · [sing-box](https://github.com/SagerNet/sing-box) (GPL-3.0+) ·
[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) (MIT) · [Electron](https://www.electronjs.org/) (MIT) ·
[Twemoji](https://github.com/jdecked/twemoji) flag artwork © Twitter, Inc. and contributors (CC-BY 4.0) · AndroidX / Jetpack Compose / Gson / kotlinx.coroutines (Apache-2.0).

### Disclaimer
This software is a networking tool provided “as is”, without warranty. You are responsible for following the laws of your country and the terms of the servers you connect to.

---

## فارسی

AmiricNG یک کلاینت رایگان و متن‌باز برای اندروید و ویندوزه. **سرور یا اشتراک ارائه نمی‌ده**؛ کانفیگ‌های خودت (VLESS، VMess، Trojan، Shadowsocks، Hysteria2، TUIC، WireGuard) یا لینک سابسکریپشن رو وارد می‌کنی.

### امکانات
- دو هسته‌ی **Xray** و **sing-box** با یک ضربه قابل تعویض (اگه سروری با هسته‌ی انتخابی اجرا نشه، خودکار عوض می‌شه)
- پشتیبانی از XHTTP، REALITY، pin کردن گواهی TLS، ECH و VLESS Encryption
- سابسکریپشن با نمایش حجم و انقضا و خط پیشرفت سفید هنگام بروزرسانی
- **QR کد:** اضافه کردن سرور/ساب با دوربین یا از روی عکس، و نمایش QR هر سرور و سابسکریپشن
- **اتصال به بهترین سرور:** با یک دکمه سرورهای همین تب تست می‌شن و به کم‌پینگ‌ترین وصل می‌شه
- تست پینگ TCP و تأخیر واقعی، **پینگ خودکار هنگام ورود** (قابل خاموش شدن)، مرتب‌سازی بر اساس تأخیر
- پرچم کشورها روی همه‌ی دستگاه‌ها (حتی ویندوز)
- مسیریابی «ایران مستقیم»، قوانین سفارشی، Fragment و Mux
- **ویندوز:** پروکسی سیستم یا TUN و دکمه‌ی **Share VPN** برای استفاده‌ی گوشی و بقیه‌ی دستگاه‌های شبکه از اتصال
- **اندروید:** هدر جمع‌شونده، تم سرمه‌ای تیره‌ی هماهنگ با لوگو، رابط فارسی / انگلیسی

### دانلود
آخرین نسخه رو از بخش **[Releases](../../releases)** بگیر. روی اندروید برای تقریباً همه‌ی گوشی‌های جدید `app-arm64-v8a-release.apk` رو نصب کن (اگه مطمئن نیستی `app-universal-release.apk`).
اپ ویندوز امضای دیجیتال نداره و ممکنه SmartScreen هشدار بده: *More info ← Run anyway*.

### ساخت با GitHub Actions
1. ریپو رو Fork کن یا فایل‌ها رو push کن.
2. **کلید امضای اندروید (فقط یک بار، روی کامپیوتر خودت):** دستورهای `keytool` و `base64` بالا رو اجرا کن، فایل `amiric.jks` رو جای امن نگه دار (هیچ‌وقت کامیتش نکن) و چهار Secret به اسم‌های `KEYSTORE_BASE64`، `KEYSTORE_PASSWORD`، `KEY_ALIAS` و `KEY_PASSWORD` بساز. بدون اون‌ها APK با کلید دیباگ امضا می‌شه (برای نصب مستقیم مشکلی نیست).
3. از تب Actions هر دو workflow (Android و Windows) رو اجرا کن، یا یک tag مثل `v1.1.0` بساز تا هر دو بیلد بشن و خودکار توی Releases منتشر بشن.

### مجوز
پروژه تحت **GPL-3.0** منتشر شده (فایل `LICENSE`). هسته‌ی Xray (MPL-2.0)، sing-box (GPL-3.0+)، hev-socks5-tunnel (MIT) و پرچم‌های Twemoji (CC-BY 4.0) بخشی از برنامه‌ان.

### سلب مسئولیت
این برنامه یک ابزار شبکه‌ست و «همین‌طور که هست» ارائه می‌شه. رعایت قوانین کشورت و شرایط سرورهایی که بهشون وصل می‌شی با خودته.
