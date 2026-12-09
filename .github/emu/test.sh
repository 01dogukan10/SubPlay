#!/usr/bin/env bash
# Sanal telefonda senaryo: ekran görüntüleri ve kayıtlar emu-sonuc/ klasörüne
set -u
APK="$1"; PKG=com.subplay.muzik; ACT=com.dogukan.muzik.MainActivity
OUT=emu-sonuc; mkdir -p $OUT
n=0
foto() { n=$((n+1)); f=$(printf "%s/%02d_%s.png" $OUT $n "$1"); adb exec-out screencap -p > "$f"; echo "📸 $f"; }
dok() { adb exec-out uiautomator dump /dev/tty 2>/dev/null | sed 's/UI hierchary dumped to.*//' > $OUT/ui_son.xml; }
# metni içeren ilk öğeye dokun (metin ya da açıklama)
bas() {
  dok
  local b; b=$(SON="${2:-}" python3 - "$1" <<'PY'
import sys,re
x=open('emu-sonuc/ui_son.xml',encoding='utf-8',errors='ignore').read()
import os
t=sys.argv[1]; bul=[]
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    tx=re.search(r' text="([^"]*)"',n); cd=re.search(r'content-desc="([^"]*)"',n)
    if (tx and t in tx.group(1)) or (cd and t in cd.group(1)):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        if b:
            x1,y1,x2,y2=map(int,b.groups()); bul.append(((x1+x2)//2,(y1+y2)//2))
if bul:
    p = bul[-1] if os.environ.get("SON") else bul[0]  # SON: en alttaki (ör. mini oynatıcı)
    print(p[0],p[1])
PY
)
  if [ -n "$b" ]; then echo "👆 '$1' -> $b"; adb shell input tap $b; return 0; fi
  echo "❌ '$1' bulunamadı"; return 1
}
bekle() { sleep "$1"; }

adb install -r -g "$APK" || exit 1
# Sanal telefonun ana ekran uygulaması sık sık "yanıt vermiyor" diyor: kapat, hata pencerelerini gizle
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher >/dev/null 2>&1; bekle 5
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb logcat -c
adb logcat -v time > $OUT/logcat.txt &
LOGPID=$!

# Emülatör açılışta sistem uygulamaları takılabiliyor: biraz bekle ve "yanıt vermiyor" pencerelerini kapat
bekle 25; sistemPenceresi 2>/dev/null; bekle 40
sistemPenceresi() { dok; grep -q "isn't responding" $OUT/ui_son.xml && { bas "Wait" || bas "Close app"; bekle 2; }; true; }
sistemPenceresi
# Hazır şarkılar: 4 kısa ses dosyası + kütüphane kaydı (YouTube'a gerek kalmadan)
adb shell am start -n $PKG/$ACT; bekle 8; sistemPenceresi
adb shell am force-stop $PKG; bekle 2
mkdir -p /tmp/ses
python3 - <<'PY'
import wave, math, struct
for ad, f in [("A",440),("B",550),("C",660),("D",770),("E",880),("F",990),("G",330),("H",370)]:
    w = wave.open(f"/tmp/ses/{ad}.wav", "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
    w.writeframes(b"".join(struct.pack("<h", int(8000*math.sin(2*math.pi*f*i/16000))) for i in range(16000*120)))
    w.close()
PY
for ad in A B C D E F G H; do adb push /tmp/ses/$ad.wav /sdcard/Android/data/$PKG/files/Music/$ad.wav >/dev/null && echo "itildi $ad"; done
cat > /tmp/ses/library.json <<'JS'
[{"id":"t1","title":"Sarki A","artist":"Taylor Swift","fileName":"A.wav","sourceUrl":"","addedAt":4},
 {"id":"t2","title":"Sarki B","artist":"Tarkan","fileName":"B.wav","sourceUrl":"","addedAt":3},
 {"id":"t3","title":"Sarki C","artist":"Drake","fileName":"C.wav","sourceUrl":"","addedAt":2},
 {"id":"t4","title":"Sarki D","artist":"Billie Eilish","fileName":"D.wav","sourceUrl":"","addedAt":1},
 {"id":"t5","title":"Tralala","artist":"Manifest","fileName":"E.wav","sourceUrl":"","addedAt":0},
 {"id":"t6","title":"Tram Yolu","artist":"Murray Gold","fileName":"F.wav","sourceUrl":"","addedAt":0},
 {"id":"t7","title":"Sarki G","artist":"Sezen Aksu","fileName":"G.wav","sourceUrl":"","addedAt":0},
 {"id":"t8","title":"Sarki H","artist":"Duman","fileName":"H.wav","sourceUrl":"","addedAt":0}]
JS
adb push /tmp/ses/library.json /data/local/tmp/library.json >/dev/null
adb shell "run-as $PKG cp /data/local/tmp/library.json files/library.json" && echo "kütüphane yazıldı"
calan() { adb shell dumpsys media_session | grep -m1 -o "description=[^,]*" | sed 's/description=//'; }
kayit() { echo "$1 -> $(calan)" | tee -a $OUT/gecisler.txt; }

adb shell am start -n $PKG/$ACT; bekle 8; sistemPenceresi; foto kutuphane
# Paylaşılan liste bağlantısı: 2 şarkı kütüphanede var, 1'i YouTube kimliğiyle
VERI=$(python3 -c "
import zlib,json,base64
j=json.dumps({'v':1,'a':'Arkadaştan Gelen','s':[['Taylor Swift','Sarki A'],['Tarkan','Sarki B'],['Rick Astley','Never Gonna Give You Up','dQw4w9WgXcQ']]},ensure_ascii=False).encode()
c=zlib.compressobj(9,zlib.DEFLATED,-15); d=c.compress(j)+c.flush()
print(base64.urlsafe_b64encode(d).decode().rstrip('='))")
echo "$VERI" > $OUT/veri.txt
# 1) subplay://liste/… bağlantısına dokunulmuş gibi
adb shell am start -a android.intent.action.VIEW -d "subplay://liste/$VERI"; bekle 5; foto gelen_liste
bas "Ekle" son; bekle 6; foto eklendi
adb shell "run-as $PKG cat files/playlists.json" > $OUT/playlists.json
python3 - $OUT <<'PY' | tee $OUT/sonuc.txt
import json,sys
l=json.load(open(sys.argv[1]+"/playlists.json"))
p=[x for x in l if x.get("name")=="Arkadaştan Gelen"]
print("liste:", json.dumps(p, ensure_ascii=False))
ok = p and p[0]["trackIds"][:2]==["t1","t2"]
print("BAGLANTI", "TAMAM" if ok else "HATA")
PY
# 2) Web sayfası bağlantısı (https) uygulamaya doğrudan verilirse
adb shell am start -a android.intent.action.VIEW -d "'https://01dogukan10.github.io/SubPlay/liste#$VERI'" -p $PKG; bekle 5; foto https_baglanti
dok; grep -q "Arkadaştan Gelen" $OUT/ui_son.xml && echo "HTTPS TAMAM" | tee -a $OUT/sonuc.txt || echo "HTTPS HATA" | tee -a $OUT/sonuc.txt
bas "Vazgeç"; bekle 2
# 3) Metin olarak paylaşıldıysa (WhatsApp'tan "Paylaş → SubPlay")
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'🎵 Liste: https://01dogukan10.github.io/SubPlay/liste#$VERI'" -n $PKG/$ACT; bekle 5; foto metin_paylasim
dok; grep -q "Arkadaştan Gelen" $OUT/ui_son.xml && echo "METIN TAMAM" | tee -a $OUT/sonuc.txt || echo "METIN HATA" | tee -a $OUT/sonuc.txt
bas "Vazgeç"; bekle 2
# 4) Bir listeyi paylaş menüsü: bağlantı seçeneği var mı
bas "Listeler"; bekle 3; bas "Arkadaştan Gelen"; bekle 3; foto liste_ekrani
bas "Paylaş"; bekle 2; foto paylas_menu
bas "Bağlantı olarak paylaş" && { bekle 3; foto paylas_secici; }
adb shell input keyevent KEYCODE_BACK; bekle 1
kill $LOGPID 2>/dev/null
grep -E "AndroidRuntime|FATAL|$PKG|SubPlay" $OUT/logcat.txt | tail -300 > $OUT/logcat_ozet.txt
exit 0
