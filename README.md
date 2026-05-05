# Jarvis Wake — Android APK

"Jarvis ben geldim" deyince PC'ye Wake-on-LAN paketi gonderir.

## Hizli Kurulum (Android Studio yok)

1. Yeni bir GitHub repo olustur, bu klasoru push'la:
   ```bash
   git init
   git add .
   git commit -m "Initial commit"
   git remote add origin https://github.com/<KULLANICI>/<REPO>.git
   git branch -M main
   git push -u origin main
   ```
2. GitHub'da Actions sekmesine git → "Build APK" workflow'u kendi calisir.
3. Bittiginde "Artifacts" altinda **JarvisWake-debug.apk** olacak. Indir.
4. Telefona kopyala, ac → "Bilinmeyen kaynak" iznini ver → kur.

## Kullanim

1. Uygulamayi ac, MAC ve broadcast IP'yi gir, **Kaydet**.
2. **TEST: Hemen WoL gonder** ile manual test et — PC uyaniyorsa devam.
3. **Dinlemeyi BASLAT** → mikrofon izni ver.
4. Telefonu masastunde tut, "Jarvis ben geldim" de — PC uyanir.

## Sorun Giderme

- **Sesi tanimiyor:** Cihazda Google Voice arama servisi olmali. Play Store'dan
  Google'i guncelle, ses tanima dilini Turkce yap.
- **WoL gonderiliyor ama PC uyanmiyor:** Fast Startup, BIOS'ta WoL ve Realtek
  "Shutdown Wake-On-LAN" ayarlarini kontrol et.
- **Servis arka planda kapaniyor:** Pil optimizasyonundan uygulamayi muaf tut
  (Settings → Apps → Jarvis Wake → Battery → Unrestricted).

## Notlar

- Min SDK 24 (Android 7.0+).
- Yerel ag araciligiyla calisir; telefonun PC ile ayni Wi-Fi'da olmasi gerekir.
- Sadece kisisel kullanim icin tasarlandi; sertifika imzalanmamis (debug APK).
