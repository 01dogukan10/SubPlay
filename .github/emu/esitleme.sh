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


KOK=$PWD
# ---------- Bilgisayar tarafı (sanal ekranda masaüstü SubPlay) ----------
export XDG_DATA_HOME=$KOK/pcveri; PCV=$XDG_DATA_HOME/SubPlay; mkdir -p $PCV $KOK/pcmuzik
python3 - "$KOK/pcmuzik" "$PCV" <<'PY'
import sys, json, math, struct, wave, os, time
m, v = sys.argv[1], sys.argv[2]
lib=[]
for i,(s,a) in enumerate([("Masaüstü Sanatçı","Bilgisayar Şarkısı 1"),("Masaüstü Sanatçı","Bilgisayar Şarkısı 2")]):
    ad=f"pc{i}.wav"; w=wave.open(os.path.join(m,ad),"w"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
    w.writeframes(b"".join(struct.pack("<h",int(6000*math.sin(2*math.pi*300*n/16000))) for n in range(16000*20))); w.close()
    lib.append({"id":f"pc{i}","title":a,"artist":s,"fileName":ad,"sourceUrl":"dosya:"+ad,"addedAt":int(time.time()*1000),"cover":"","videoId":"","album":""})
json.dump(lib,open(os.path.join(v,"library.json"),"w"))
json.dump([{"id":"begendiklerim","name":"Beğendiklerim","trackIds":["pc0"],"cover":"","kaynak":""}],open(os.path.join(v,"playlists.json"),"w"))
json.dump({"muzik_klasoru":m,"son_pencere":json.dumps({"w":1280,"h":800,"x":0,"y":0,"buyuk":False}),"panel":""},open(os.path.join(v,"ayarlar.json"),"w"))
PY
Xvfb :99 -screen 0 1280x800x24 >/dev/null 2>&1 &
export DISPLAY=:99
SUBPLAY_TEST_KOD=654321 SUBPLAY_MPV_EK="--ao=null" desktop/build/compose/binaries/main/app/SubPlay/bin/SubPlay > $OUT/pc.log 2>&1 &
PCPID=$!
pcfoto() { import -window root "$OUT/pc_$1.png"; echo "📸 pc_$1"; }
sleep 25
curl -s -m 10 http://127.0.0.1:47390/merhaba | tee $OUT/merhaba.json; echo
PCID=$(python3 -c "import json;print(json.load(open('$OUT/merhaba.json'))['id'])")
ANAHTAR=$(curl -s -m 10 -X POST -d '{"kod":"654321","cihazId":"emu","cihaz":"Sanal Telefon"}' http://127.0.0.1:47390/eslestir | python3 -c "import json,sys;print(json.load(sys.stdin)['anahtar'])")
echo "anahtar: ${ANAHTAR:0:6}…"
pcfoto once

# ---------- Telefon ----------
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

# Eşleşmeyi önceden yaz (sanal telefondan bilgisayara 10.0.2.2 üzerinden ulaşılır; Wi-Fi yayını NAT'tan geçmez)
python3 - "$PCID" "$ANAHTAR" <<'PY'
import sys, json, html
pc=json.dumps({"id":sys.argv[1],"ad":"Test Bilgisayarı","adres":"10.0.2.2","port":47390})
x=f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="pc">{html.escape(pc)}</string>
    <string name="anahtar">{sys.argv[2]}</string>
    <string name="cihaz_id">emu</string>
    <boolean name="dosyalari_indir" value="true" />
</map>
"""
open("/tmp/ses/esitleme.xml","w").write(x)
PY
adb push /tmp/ses/esitleme.xml /data/local/tmp/esitleme.xml >/dev/null
adb shell "run-as $PKG mkdir -p shared_prefs; run-as $PKG cp /data/local/tmp/esitleme.xml shared_prefs/esitleme.xml" && echo "eşleşme yazıldı"

# Uygulamayı aç: açılınca kendiliğinden eşitlemeli
adb shell am start -n $PKG/$ACT; bekle 35; sistemPenceresi; foto tel_kutuphane
python3 - "$PCV" <<'PY' | tee $OUT/pc_sonuc.txt
import json,sys,os
v=sys.argv[1]
lib=json.load(open(os.path.join(v,"library.json")))
print("bilgisayar şarkı sayısı:",len(lib))
for t in lib: print(" -",t["artist"],"-",t["title"],"| dosya:",t["fileName"] or "yok")
pl=json.load(open(os.path.join(v,"playlists.json")))
for p in pl: print("liste:",p["name"],p["trackIds"])
PY
ls -la $KOK/pcmuzik | tee -a $OUT/pc_sonuc.txt
adb shell "run-as $PKG cat files/library.json" > $OUT/tel_library.json
python3 -c "
import json; l=json.load(open('$OUT/tel_library.json')); print('telefon şarkı sayısı:',len(l)); [print(' -',t['title'],'| dosya:',t['fileName'] or 'yok') for t in l]" | tee $OUT/tel_sonuc.txt
pcfoto sonra
# Ayarlar sekmesindeki bölüm
bas "Ayarlar"; bekle 2
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1800 540 500 300; bekle 1; done
foto tel_ayarlar_alt
bas "Bilgisayarla" && foto tel_esitleme_bolumu
dok; grep -o 'text="[^"]*eşitle[^"]*"' $OUT/ui_son.xml | head
kill $LOGPID 2>/dev/null; kill $PCPID 2>/dev/null
grep -E "AndroidRuntime|FATAL|$PKG|SubPlay" $OUT/logcat.txt | tail -300 > $OUT/logcat_ozet.txt
exit 0
