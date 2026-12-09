#!/usr/bin/env bash
# Masaüstü uygulamasını sanal ekranda (Xvfb) açıp ekran görüntüsü alır, eşitlemeyi curl ile dener.
set -u
KOK=$PWD
OUT=$KOK/sonuc; mkdir -p $OUT
export XDG_DATA_HOME=$KOK/veri
VERI=$XDG_DATA_HOME/SubPlay; mkdir -p $VERI
MUZIK=$KOK/muzik; mkdir -p $MUZIK

# Deneme şarkıları (sessiz olmayan kısa WAV)
python3 - "$MUZIK" "$VERI" <<'PY'
import sys, json, math, struct, wave, os, uuid, time
muzik, veri = sys.argv[1], sys.argv[2]
sarkilar = [("Tarkan","Kuzu Kuzu"),("Sezen Aksu","Gülümse"),("Duman","Bu Akşam"),("maNga","Bir Kadın Çizeceksin"),("Mor ve Ötesi","Bir Derdim Var"),("Teoman","İstanbul'da Sonbahar")]
lib=[]
for i,(s,a) in enumerate(sarkilar):
    ad=f"{s} - {a}.wav"
    w=wave.open(os.path.join(muzik,ad),"w"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(22050)
    fr=b"".join(struct.pack("<h",int(8000*math.sin(2*math.pi*(220+40*i)*n/22050))) for n in range(22050*40))
    w.writeframes(fr); w.close()
    lib.append({"id":f"t{i}","title":a,"artist":s,"fileName":ad,"sourceUrl":"dosya:"+ad,"addedAt":int(time.time()*1000)-i*86400000,"cover":"","videoId":"","album":""})
json.dump(lib,open(os.path.join(veri,"library.json"),"w"))
json.dump([{"id":"begendiklerim","name":"Beğendiklerim","trackIds":["t0","t2"],"cover":"","kaynak":""},
           {"id":"l1","name":"Yolculuk","trackIds":["t1","t3","t4"],"cover":"","kaynak":""}],open(os.path.join(veri,"playlists.json"),"w"))
json.dump({"muzik_klasoru":muzik,"son_pencere":json.dumps({"w":1280,"h":800,"x":0,"y":0,"buyuk":False}),"panel":"sira","neon":True},open(os.path.join(veri,"ayarlar.json"),"w"))
PY

Xvfb :99 -screen 0 1280x800x24 >/dev/null 2>&1 &
export DISPLAY=:99
sleep 2
export SUBPLAY_TEST_KOD=123456
export SUBPLAY_MPV_EK="--ao=null"
APP=desktop/build/compose/binaries/main/app/SubPlay/bin/SubPlay
$APP > $OUT/uygulama.log 2>&1 &
PID=$!
foto() { sleep "${2:-2}"; import -window root "$OUT/$1.png"; echo "foto $1"; }
tik() { xdotool mousemove "$1" "$2" click 1; }
cift() { xdotool mousemove "$1" "$2" click --repeat 2 --delay 80 1; }

foto 01-acilis 30
xwininfo -root -tree | grep -i subplay | head -5 > $OUT/pencereler.txt
cift 600 300; foto 02-cal 4
foto 03-caliyor 5
# Bir şarkıya tek tıklayıp (seç) boşluğa basınca çal/duraklat çalışıyor mu?
echo "bosluk once: $(playerctl -p subplay status)" > $OUT/bosluk.txt
xdotool mousemove 600 414 click 1; sleep 1; xdotool key space; sleep 2
echo "bosluk sonra: $(playerctl -p subplay status)" >> $OUT/bosluk.txt
xdotool key space; sleep 2; echo "bosluk tekrar: $(playerctl -p subplay status)" >> $OUT/bosluk.txt
xdotool key ctrl+a; sleep 1; foto 03a-ctrl-a 1; xdotool key Escape; sleep 1
cat $OUT/bosluk.txt
# Linux medya denetimi (MPRIS)
{ echo "oynaticilar: $(playerctl -l 2>&1)"; playerctl -p subplay metadata 2>&1; echo "durum: $(playerctl -p subplay status 2>&1)"; } > $OUT/mpris.txt
playerctl -p subplay next; sleep 3; echo "sonraki sonrası: $(playerctl -p subplay metadata title 2>&1)" >> $OUT/mpris.txt
playerctl -p subplay play-pause; sleep 2; echo "duraklat sonrası: $(playerctl -p subplay status 2>&1)" >> $OUT/mpris.txt
playerctl -p subplay play-pause; sleep 1
cat $OUT/mpris.txt
# KDE sistem tepsisi (StatusNotifier + menü)
SNI=$(gdbus call --session --dest org.freedesktop.DBus --object-path /org/freedesktop/DBus --method org.freedesktop.DBus.ListNames | grep -o "org.kde.StatusNotifierItem-[0-9]*-1" | head -1)
{
echo "tepsi adı: $SNI"
gdbus call --session --dest $SNI --object-path /StatusNotifierItem --method org.freedesktop.DBus.Properties.Get org.kde.StatusNotifierItem Title
gdbus call --session --dest $SNI --object-path /StatusNotifierItem --method org.freedesktop.DBus.Properties.Get org.kde.StatusNotifierItem Menu
gdbus call --session --dest $SNI --object-path /StatusNotifierItem --method org.freedesktop.DBus.Properties.Get org.kde.StatusNotifierItem IconPixmap | head -c 120; echo
gdbus call --session --dest $SNI --object-path /MenuBar --method com.canonical.dbusmenu.GetLayout -- 0 -1 "@as []"
echo "önce: $(playerctl -p subplay metadata title)"
gdbus call --session --dest $SNI --object-path /MenuBar --method com.canonical.dbusmenu.Event 4 clicked "<int32 0>" "uint32 0"
sleep 3; echo "menüden Sonraki sonrası: $(playerctl -p subplay metadata title)"
gdbus call --session --dest $SNI --object-path /StatusNotifierItem --method org.kde.StatusNotifierItem.Activate 0 0
sleep 2; echo "sol tık sonrası pencere: $(xdotool search --onlyvisible --name SubPlay | wc -l) görünür"
gdbus call --session --dest $SNI --object-path /StatusNotifierItem --method org.kde.StatusNotifierItem.Activate 0 0
sleep 2; echo "ikinci sol tık sonrası pencere: $(xdotool search --onlyvisible --name SubPlay | wc -l) görünür"
} 2>&1 | tee $OUT/tepsi.txt
tik 80 479; foto 03b-liste 3
tik 130 132; sleep 2; xdotool mousemove 500 300 click 3; foto 03c-sagtik 2; xdotool key Escape
tik 130 220; foto 04-listeler 3
tik 130 264; foto 05-podcast 6
tik 130 308; foto 06-istatistik 3
tik 130 352; foto 07-ayarlar 3
xdotool mousemove 600 400; for k in 1 2 3 4 5 6 7 8; do xdotool click 5; done; foto 07b-ayarlar-alt 2
tik 130 132; sleep 2; tik 410 157; foto 07c-sanatcilar 2; tik 307 157; sleep 1
xdotool mousemove 600 310 click 1; xdotool keydown ctrl; xdotool mousemove 600 362 click 1; xdotool mousemove 600 414 click 1; xdotool keyup ctrl; foto 07d-coklu-secim 2
tik 130 70; xdotool type --delay 40 "duman"; foto 07e-genel-arama 3
tik 130 176; foto 08-ekle 2
xdotool type --delay 40 "tarkan kuzu kuzu"; xdotool key Return; foto 09-arama 25
tik 728 357; foto 09b-onizleme 25
tik 1034 753; foto 09c-sozler 10
tik 1082 753

# Eşitleme: telefon gibi davran
PORT=47390
curl -s -m 10 http://127.0.0.1:$PORT/merhaba > $OUT/merhaba.json
curl -s -m 10 -X POST -d '{"kod":"123456","cihazId":"tel1","cihaz":"Test Telefon"}' http://127.0.0.1:$PORT/eslestir > $OUT/eslestir.json
ANAHTAR=$(python3 -c "import json;print(json.load(open('$OUT/eslestir.json')).get('anahtar',''))")
cat > $OUT/tel.json <<'J'
{"cihazId":"tel1",
 "sarkilar":[{"id":"t0","title":"Kuzu Kuzu","artist":"Tarkan","fileName":"","sourceUrl":"dosya:x","addedAt":1,"cover":"","videoId":"","album":""},
             {"id":"p9","title":"Telefondan Gelen","artist":"Sertab Erener","fileName":"","sourceUrl":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","addedAt":2,"cover":"","videoId":"dQw4w9WgXcQ","album":""}],
 "listeler":[{"id":"begendiklerim","name":"Beğendiklerim","trackIds":["p9","t0"],"cover":"","kaynak":""}],
 "podcastlar":[], "bolumDurum":{},
 "dinlemeler":[{"id":"t0","t":1700000000000,"ms":120000}],
 "dosyalar":[], "kapaklar":[]}
J
curl -s -m 30 -X POST -H "X-Anahtar: $ANAHTAR" --data-binary @$OUT/tel.json http://127.0.0.1:$PORT/esitle > $OUT/esitle.json
python3 - $OUT <<'PY'
import json,sys
o=sys.argv[1]
r=json.load(open(o+"/esitle.json"))
s=sorted(t["id"] for t in r.get("sarkilar",[]))
l={x["name"]:x["trackIds"] for x in r.get("listeler",[])}
print("1. esitleme sarkilar:",s); print("listeler:",l); print("dinleme:",len(r.get("dinlemeler",[])))
print("SONUC1", "TAMAM" if s==sorted(["t0","t1","t2","t3","t4","t5","p9"]) and l.get("Beğendiklerim")==["p9","t0","t2"] else "HATA")
# 2. eşitleme: telefonda t5 silindi, Yolculuk listesinin adı değişti
tel=dict(cihazId="tel1", podcastlar=[], bolumDurum={}, dinlemeler=[], dosyalar=[], kapaklar=[])
tel["sarkilar"]=[t for t in r["sarkilar"] if t["id"]!="t5"]
tel["listeler"]=[dict(x, name=("Uzun Yol" if x["name"]=="Yolculuk" else x["name"])) for x in r["listeler"]]
json.dump(tel,open(o+"/tel2.json","w"))
PY
curl -s -m 30 -X POST -H "X-Anahtar: $ANAHTAR" --data-binary @$OUT/tel2.json http://127.0.0.1:$PORT/esitle > $OUT/esitle2.json
python3 - $OUT <<'PY'
import json,sys
o=sys.argv[1]
r=json.load(open(o+"/esitle2.json"))
s=sorted(t["id"] for t in r.get("sarkilar",[]))
l=[x["name"] for x in r.get("listeler",[])]
print("2. esitleme sarkilar:",s,"listeler:",l)
print("SONUC2", "TAMAM" if "t5" not in s and "Uzun Yol" in l and "Yolculuk" not in l else "HATA")
PY
tik 130 132; foto 10-esitleme-sonrasi 4
# İkinci kez açılınca çıkmalı ve açık olanın penceresini öne getirmeli
xdotool search --name "SubPlay" windowminimize 2>/dev/null; sleep 1
timeout 25 $APP > $OUT/ikinci.log 2>&1; echo "IKINCI_ACILIS cikis=$?"
foto 11-ikinci-acilis 3
cp $VERI/*.json $OUT/ 2>/dev/null
# Tepsi menüsünden Çıkış
gdbus call --session --dest $SNI --object-path /MenuBar --method com.canonical.dbusmenu.Event 7 clicked "<int32 0>" "uint32 0" >/dev/null 2>&1
sleep 6; if kill -0 $PID 2>/dev/null; then echo "CIKIS: HATA (hala acik)"; kill $PID; else echo "CIKIS: TAMAM"; fi
sleep 2
cat $OUT/uygulama.log | tail -50
