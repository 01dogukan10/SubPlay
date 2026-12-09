#!/usr/bin/env bash
# Yeni özellikler: Discord durumu (sahte Discord ile), mini oynatıcı, liste bağlantısı, subplay:// kaydı.
set -u
KOK=$PWD
OUT=$KOK/sonuc; mkdir -p $OUT
export XDG_DATA_HOME=$KOK/veri
export XDG_RUNTIME_DIR=$KOK/calisma; mkdir -p $XDG_RUNTIME_DIR; chmod 700 $XDG_RUNTIME_DIR
VERI=$XDG_DATA_HOME/SubPlay; mkdir -p $VERI
MUZIK=$KOK/muzik; mkdir -p $MUZIK

python3 - "$MUZIK" "$VERI" <<'PY'
import sys, json, math, struct, wave, os, time
muzik, veri = sys.argv[1], sys.argv[2]
sarkilar = [("Tarkan","Kuzu Kuzu","dQw4w9WgXcQ"),("Sezen Aksu","Gülümse",""),("Duman","Bu Akşam",""),("maNga","Bir Kadın Çizeceksin","")]
lib=[]
for i,(s,a,v) in enumerate(sarkilar):
    ad=f"{s} - {a}.wav"
    w=wave.open(os.path.join(muzik,ad),"w"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(22050)
    w.writeframes(b"".join(struct.pack("<h",int(8000*math.sin(2*math.pi*(220+40*i)*n/22050))) for n in range(22050*60))); w.close()
    lib.append({"id":f"t{i}","title":a,"artist":s,"fileName":ad,"sourceUrl":"dosya:"+ad,"addedAt":int(time.time()*1000)-i*86400000,"cover":"","videoId":v,"album":"Test Albümü"})
json.dump(lib,open(os.path.join(veri,"library.json"),"w"))
json.dump([{"id":"begendiklerim","name":"Beğendiklerim","trackIds":["t0"],"cover":"","kaynak":""},
           {"id":"l1","name":"Yolculuk","trackIds":["t1","t2"],"cover":"","kaynak":""}],open(os.path.join(veri,"playlists.json"),"w"))
json.dump({"muzik_klasoru":muzik,"son_pencere":json.dumps({"w":1280,"h":800,"x":0,"y":0,"buyuk":False}),"panel":"sira"},open(os.path.join(veri,"ayarlar.json"),"w"))
PY

# Sahte Discord: IPC soketini dinler, gelen her mesajı kaydeder ve cevaplar
python3 - "$XDG_RUNTIME_DIR/discord-ipc-0" "$OUT/discord.txt" <<'PY' &
import socket, struct, json, sys, os
yol, kayit = sys.argv[1], sys.argv[2]
s = socket.socket(socket.AF_UNIX); s.bind(yol); s.listen(5)
def oku(c, n):
    b = b""
    while len(b) < n:
        p = c.recv(n - len(b))
        if not p: raise EOFError
        b += p
    return b
while True:
    c, _ = s.accept()
    try:
        while True:
            op, n = struct.unpack("<ii", oku(c, 8)); j = json.loads(oku(c, n))
            open(kayit, "a").write(json.dumps({"op": op, **j}, ensure_ascii=False) + "\n")
            cevap = {"cmd": "DISPATCH", "evt": "READY", "data": {"v": 1}} if op == 0 else {"cmd": j.get("cmd"), "nonce": j.get("nonce"), "evt": None, "data": {}}
            v = json.dumps(cevap).encode(); c.sendall(struct.pack("<ii", 1, len(v)) + v)
    except EOFError:
        c.close()
PY
DPID=$!

Xvfb :99 -screen 0 1280x800x24 >/dev/null 2>&1 &
export DISPLAY=:99
sleep 2
export SUBPLAY_MPV_EK="--ao=null"
export SUBPLAY_DISCORD_ID=111122223333
APP=desktop/build/compose/binaries/main/app/SubPlay/bin/SubPlay
$APP > $OUT/uygulama.log 2>&1 &
PID=$!
foto() { sleep "${2:-2}"; import -window root "$OUT/$1.png"; echo "foto $1"; }
tik() { xdotool mousemove "$1" "$2" click 1; }
cift() { xdotool mousemove "$1" "$2" click --repeat 2 --delay 80 1; }

foto 01-acilis 30
# 1) Discord: şarkı çal → durum gönderilmeli
cift 600 300; sleep 8
echo "çalan: $(playerctl -p subplay metadata title)" > $OUT/sonuc.txt
playerctl -p subplay pause; sleep 6
playerctl -p subplay play; sleep 6
python3 - $OUT <<'PY' | tee -a $OUT/sonuc.txt
import json,sys
o=sys.argv[1]
try: l=[json.loads(x) for x in open(o+"/discord.txt")]
except Exception: l=[]
el=[x for x in l if x.get("op")==0]
akt=[x for x in l if x.get("cmd")=="SET_ACTIVITY"]
print("el sıkışma:", len(el), el[:1])
for a in akt: print("  ->", json.dumps(a["args"].get("activity"), ensure_ascii=False)[:400])
dolu=[a for a in akt if a["args"].get("activity")]
bos=[a for a in akt if not a["args"].get("activity")]
ok = bool(el) and dolu and bos and dolu[0]["args"]["activity"]["details"] and dolu[-1]["args"]["activity"].get("type")==2
print("DISCORD", "TAMAM" if ok else "HATA")
PY
foto 02-caliyor 1

# 2) Mini oynatıcı (Ctrl+M) → ana pencere gizlenmeli, mini görünmeli
xdotool search --onlyvisible --name "SubPlay" | head -1 | xargs -r xdotool windowactivate 2>/dev/null; sleep 1
xdotool key ctrl+m; sleep 3
{ echo "mini açıkken görünen pencereler:"; for w in $(xdotool search --onlyvisible --name "SubPlay"); do echo "  $(xdotool getwindowname $w) $(xdotool getwindowgeometry $w | tr '\n' ' ')"; done; } | tee -a $OUT/sonuc.txt
foto 03-mini 1
MINI=$(xdotool search --onlyvisible --name "SubPlay mini" | head -1)
if [ -n "$MINI" ]; then
  eval $(xdotool getwindowgeometry --shell $MINI)
  # Çal/duraklat düğmesi (kapaktan sonra, ikinci düğme)
  ONCE=$(playerctl -p subplay status)
  xdotool mousemove $((X+10+72+10+34+19)) $((Y+8+50+19)) click 1; sleep 2
  echo "mini çal/duraklat: $ONCE -> $(playerctl -p subplay status)" | tee -a $OUT/sonuc.txt
  foto 03b-mini-duraklat 1
  xdotool mousemove $((X+10+72+10+34+19)) $((Y+8+50+19)) click 1; sleep 1
  # Büyük pencereye dön düğmesi (sağ alttaki)
  xdotool mousemove $((X+WIDTH-19)) $((Y+8+30+15+30)) click 1; sleep 3
  echo "büyüt sonrası mini: $(xdotool search --onlyvisible --name 'SubPlay mini' | wc -l), ana: $(xdotool search --onlyvisible --name ' — SubPlay' | wc -l)" | tee -a $OUT/sonuc.txt
  foto 03c-buyutuldu 1
else
  echo "MINI: pencere yok" | tee -a $OUT/sonuc.txt
fi

# 3) Liste bağlantısı: ikinci açılış bağlantıyı açık olana iletir, onay penceresi çıkar
VERIB=$(python3 -c "
import zlib,json,base64
j=json.dumps({'v':1,'a':'Arkadaştan Gelen','s':[['Tarkan','Kuzu Kuzu','dQw4w9WgXcQ'],['Barış Manço','Gülpembe'],['Duman','Bu Akşam']]},ensure_ascii=False).encode()
c=zlib.compressobj(9,zlib.DEFLATED,-15); d=c.compress(j)+c.flush()
print(base64.urlsafe_b64encode(d).decode().rstrip('='))")
echo "subplay://liste/$VERIB" > $OUT/baglanti.txt
timeout 25 $APP "subplay://liste/$VERIB" > $OUT/ikinci.log 2>&1; echo "ikinci açılış çıkış=$?" | tee -a $OUT/sonuc.txt
foto 04-gelen-liste 3
tik 830 508; sleep 15; foto 04b-eklendi 1
python3 - $VERI <<'PY' | tee -a $OUT/sonuc.txt
import json,sys
l=json.load(open(sys.argv[1]+"/playlists.json"))
p=[x for x in l if x["name"]=="Arkadaştan Gelen"]
print("gelen liste:", p)
print("EKLEME", "TAMAM" if p and len(p[0]["trackIds"])>=2 and p[0]["trackIds"][0]=="t0" else "HATA")
PY
# Bilgisayarın ürettiği bağlantıyı (uygulamanın kendi koduyla) üret, Python ve web sayfası mantığıyla çöz
CP=$(find desktop/build/compose/binaries/main/app/SubPlay -name "*.jar" | tr '\n' ':')
cat > /tmp/kod.jsh <<'J'
var l = java.util.List.of(new subplay.ListePaylasimi.Sarki("Tarkan", "Şımarık", "dQw4w9WgXcQ"), new subplay.ListePaylasimi.Sarki("Duman", "Bu Akşam", null));
var b = subplay.ListePaylasimi.INSTANCE.baglanti("Deneme ğüşıöç 🎵", l);
System.out.println("BAGLANTI " + b);
System.out.println("GERI " + subplay.ListePaylasimi.INSTANCE.coz("bak: " + b + " güzel"));
System.out.println("GERI2 " + subplay.ListePaylasimi.INSTANCE.coz(b.replace("https://01dogukan10.github.io/SubPlay/liste#", "subplay://liste/")));
/exit
J
jshell --class-path "$CP" /tmp/kod.jsh 2>&1 | tee $OUT/jshell.txt
python3 - $OUT <<'PY' | tee -a $OUT/sonuc.txt
import zlib,base64,json,sys
t=open(sys.argv[1]+"/jshell.txt").read()
b=[x for x in t.splitlines() if x.startswith("BAGLANTI ")][0].split("#",1)[1]
j=json.loads(zlib.decompress(base64.urlsafe_b64decode(b+"="*(-len(b)%4)),-15))
print("python çözdü:", j)
ok = j["a"]=="Deneme ğüşıöç 🎵" and j["s"][0]==["Tarkan","Şımarık","dQw4w9WgXcQ"] and j["s"][1]==["Duman","Bu Akşam"] and "GERI Paylasilan(ad=Deneme" in t and "GERI2 Paylasilan(ad=Deneme" in t
print("KODLAMA", "TAMAM" if ok else "HATA")
PY

# 4) subplay:// kaydı
{ echo "kayıt dosyası:"; cat $XDG_DATA_HOME/applications/subplay-baglanti.desktop 2>&1; echo "xdg-mime: $(XDG_DATA_HOME=$XDG_DATA_HOME xdg-mime query default x-scheme-handler/subplay 2>&1)"; } | tee -a $OUT/sonuc.txt

# Ayarlarda Discord bölümü
cp $VERI/*.json $OUT/ 2>/dev/null
kill $DPID 2>/dev/null
tail -40 $OUT/uygulama.log
