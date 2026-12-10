AASANI — Life Made Easier. (Web & PWA Deployment Package)
Developed by ILMORA Technology

Version Synchronization:
- Web / PWA Bundle Version: 1.9.0 (Build 10 — web-dist/)
- Companion Android APK: versionName 1.9.0 | versionCode 10 (com.aistudio.ilmora.kxmpzq)
- Official GitHub Repository: https://github.com/howiearn53-cyber/ilmora-technologies

Included Files:
- index.html : Complete AASANI customer storefront, Makli FREE COD cart & checkout, Urdu RTL, Dark Mode, Family Shopping List, Smart Shop Assistant, Rider Portal, and Admin Command Center
- manifest.webmanifest : Installable PWA manifest (AASANI, Soft Blue #1D63D8 / #EEF5FC, extracted logo icons)
- sw.js : Network-first HTML / cache-first asset service worker (aasani-v1.9.0-b10)
- icons/ : aasani-symbol.png (256x256), icon-192.png, icon-512.png, apple-touch-icon.png

Deployment & Security Instructions:
1. Static Web / PWA Hosting:
   - Upload the entire web-dist/ directory (index.html, manifest.webmanifest, sw.js, icons/) to an HTTPS host (Cloudflare Pages, Netlify, Vercel, Firebase Hosting, or cPanel over TLS).
   - Never serve Admin panels over plain HTTP in production.
2. Optional Backend Deployment (HTTPS for GitHub Publishing & Shopping List Sync Only):
   - Admin authentication in Android and Web runs 100% locally without any external backend dependency.
   - If deploying /backend (backend/server.js), configure secrets strictly in backend environment variables (GITHUB_TOKEN, ILMORA_ADMIN_SECRET, ALLOWED_ORIGINS).
3. Staff Access & Device-Local Admin Security:
   - Tap the AASANI brand emblem 5 times to open Staff Sign In.
   - Admin uses fixed username "admin" with SecureRandom initial password setup & Keystore-protected salted PBKDF2 hash.
   - Rider accounts are managed inside Admin -> Riders (isolated from Admin credentials).
