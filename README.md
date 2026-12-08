# SubPlay

YouTube ve Spotify'dan şarkı ekleyip dinlediğin, istersen indirip internetsiz çaldığın müzik uygulaması.
Android, Windows ve Linux'ta çalışır.

> Kişisel kullanım için yapılmıştır. YouTube'dan indirme YouTube'un kullanım şartlarına aykırıdır.

## Kurulum

En yeni sürümü sağdaki **Releases** bölümünden indir:

| Cihaz | Dosya | Not |
|---|---|---|
| Android 7+ | `subplay.apk` | "Bilinmeyen uygulama" uyarısında izin ver |
| Windows | `SubPlay-…-windows.msi` | Yönetici izni istemez |
| Arch Linux | `SubPlay-…-linux.tar.gz` | Bir klasöre aç, `SubPlay/bin/SubPlay` ile başlat. Ses için **mpv** gerekir (`sudo pacman -S mpv` / `sudo apt install mpv`) |
| Debian/Ubuntu | `SubPlay-…-linux.deb` | mpv burada da gerekir |

Yeni sürüm çıkınca uygulama kendisi haber verir ve kurar.

## Neler yapabilir?

- **Ekleme:** şarkı adıyla ara, ya da YouTube / Spotify linki (şarkı, albüm, liste) yapıştır. Önce dinleyip sonra ekleyebilir ya da indirebilirsin.
- **Listeler:** kendi listelerin, Spotify/YouTube'dan kendiliğinden güncellenen listeler, iki listeyi harmanlayan karışım listeleri ve otomatik listeler (en çok dinlenenler, son eklenenler…).
- **Dinleme:** karışık çalma, akıllı karıştırma (✦, benzer şarkılar araya girer), şarkıdan radyo, zamanlı şarkı sözleri, uyku zamanlayıcısı, ekolayzır.
- **Podcast:** ara, abone ol, kaldığın yerden devam et, hızlı dinle, indir. İlgi alanına göre öneriler.
- **Ekstralar:** istatistikler ve yıllık özet, yeni çıkanlar, gizli dinleme, geri al.
- **Sadece telefonda:** zil sesi yapma, müzikle uyanma, Bluetooth bağlanınca çalma, widget, Android Auto.

## Telefon ile bilgisayarı eşitlemek

Kütüphane, listeler, beğeniler, podcastler, kaldığın yerler ve istatistikler iki tarafta aynı kalır.
Bir tarafta sildiğin şarkı diğerinden de silinir.

- **Her yerden (GitHub ile):** iki cihazda da *Ayarlar*'da *GitHub ile bağlan*'a bas, çıkan kodu GitHub'da onayla. Veriler kendi GitHub hesabında, sadece senin görebildiğin bir notta durur. Farklı ağlarda ve mobil veride de çalışır.
- **Aynı Wi-Fi'de:** bilgisayarda *Ayarlar → Telefon eşleştir*, telefonda *Ayarlar → Bilgisayarla eşitle → Bilgisayar bul*, sonra ekrandaki kodu gir. Bu yolla şarkı dosyaları da aktarılır.

## Sık sorulanlar

- **Şarkı inmiyor / çalmıyor:** YouTube sık değişir. *Ayarlar*'dan YouTube aracını güncelle, sonra tekrar dene.
- **Spotify listesinin sadece 100 şarkısı geldi:** Spotify girişsiz 100'den fazlasını vermiyor. Premium'un varsa telefonda *Ayarlar → Spotify*'dan giriş yap.
- **Bilgisayarı kapatınca müzik durmuyor:** sistem tepsisinde çalmaya devam eder. Tepsi simgesinden ya da sol menüdeki *SubPlay'den çık* ile kapatılır.
- **Şarkılar nerede?** Telefonda `Android/data/com.subplay.muzik/files/Music/`, bilgisayarda `Müzik/SubPlay` klasöründe.

<details>
<summary>Geliştiriciler için</summary>

- Android: Kotlin, Jetpack Compose, Media3, yt-dlp (`app/`). Bilgisayar: Compose Desktop, mpv, yt-dlp (`desktop/`).
- `main`'e her push'ta GitHub Actions APK, `.msi`, `.tar.gz` ve `.deb` üretip Releases'a yükler. Sürüm numarası `surum.txt`'de, sürüm notu commit mesajından alınır.
</details>
