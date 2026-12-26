import io, zipfile, json, csv, shutil, hashlib, gzip, re, struct
if not __debug__:
 raise SystemExit("Release checks require Python without -O or PYTHONOPTIMIZE")
from pathlib import Path as P
import argparse
parser=argparse.ArgumentParser(description="Package and validate the Wayfinder release.")
parser.add_argument('--out', type=P, default=P('dist'))
out=parser.parse_args().out
out.mkdir(parents=True, exist_ok=True)
jar=P('Wayfinder-1.9.5.jar')
notes=P('README.txt')
csvfile=P('MineBounds-Skulls.csv')
# Package only reviewed paths. Never pick up scratch files from a developer checkout.
classes="""Atlas Atmosphere AuctionMixin Auctions Book Chart Codex CodexView Crafting Deadlands DetailMap DialogText Durability EchoMine HudLayout Journal MapIndex Marker Menu MutationReader PackArt PanelPosition Plushies Prefs PriceTrend QuestSoundMixin QuestSync Relief Resale Routes MiningStats Stroke Survey UpgradeLayout Walk Theme Obsidian TimerStrip Wayfinder""".split()
tests="""CodexTest AtlasMarketTest EchoMineTest ExtrasTest GuidanceTest JournalTest MarkerTest StatsTest Performance Verify""".split()
tools="""Bake Glyphs""".split()
textures={
 "codex_items": "ef4f4d933223dcc1766ad044ade595c4d4f526fe573a157927936b35f2864312",
 "codex_faces": "0a304af47da4418c91d70e9fa1ccb76083ae92671d663323ad412cacd1c65515",
 "enchants": "e38bfb29f071a04d79751643cfa8c894acde0b1237ad80057fa0885a28aa40a8",
 "region": "b7c06cfce2f7866e1b9e2cc5fef26735baa81fdcb1dc7e147ca5b2d92b9b3a11",
 "ridge": "84f1fb3c602b049b43fa58d8315351ef852fc65ed7100fa5071fc6e6b6531d10",
 "symbols": "ef878218cecd768c55e7430746b3c288fdb6683b06984bec88e4c77977216349",
 "wardenfall": "56250174354e7163cc3959d3f626b00cac79823e3884a6a0b844bba3a72fa440",
 "world": "b649cfa263c0fed07157dae0abd37e606f060d5d9570c1b5819e8228642ec77e"
}
resources=set("""fabric.mod.json wf-accents.gz wf-book.gz wf-codex.gz wf-durability.tsv wf-ground.gz wf-mixins.json
wf-places.tsv wf-relief.gz wf-timers.tsv wf-tint.gz assets/mb_wayfinder/lang/en_us.json""".split())
for image in textures:
 resources.add('assets/mb_wayfinder/textures/'+image+'.png')
for image in ('world','ridge','region','wardenfall'):
 resources.add('assets/mb_wayfinder/textures/'+image+'.png.mcmeta')
sources=(['src/wayfinder/'+n+'.java' for n in classes]+['tests/'+n+'.java' for n in tests]+
         ['tools/'+n+'.java' for n in tools]+['res/'+n for n in sorted(resources)])
for path in [jar,notes,csvfile,P("LICENSE"),P("Build.ps1"),*map(P,sources)]:
 assert path.is_file() and not path.is_symlink() and path.resolve()==P.cwd()/path,path
def audit(z):
 assert len(z.namelist())==len(set(z.namelist())), "Duplicate archive entry"
 for key in z.namelist():
  assert all(k not in key.lower() for k in ['settings.properties','companion.json','survey.gz','strata','tokens','link/','displaylog','session','accounts','options.txt','private-map','logs/','..']),key
  assert not key.startswith('/') and '\\' not in key and ':' not in key,key
  b=z.read(key)
  if key.endswith('.gz'):b=gzip.decompress(b)
  if key.endswith('.class'):
   assert not any(x in b for x in (b'java/net/',b'javax/net/',b'java/lang/ProcessBuilder',b'java/lang/Runtime\x01',b'java/lang/Runtime;')),key
  if not key.endswith(('.jar','.png')):
   assert not re.search(rb'(?i)gh[pousr]_[a-z0-9]{30}|github_pat_|-----BEGIN .*PRIVATE KEY|Bearer [a-z0-9_-]{12}|[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}',b),key
  assert all(k not in b.lower() for k in [b'c:\\users\\',b'127.0.0.1',b'java/net/socket',b'java/net/http',b'strata guide',b'companion.json',b'httpclient']),key
with zipfile.ZipFile(jar) as z:
 assert z.testzip() is None
 audit(z)
 names=z.namelist()
 allowed={'wayfinder/'+('mixin/' if n.endswith('Mixin') else '')+n for n in classes}
 for n in names:
  if n.endswith('.class'):
   assert n.split('$')[0].removesuffix('.class') in allowed and re.fullmatch(r'wayfinder/(?:mixin/)?[\w$]+\.class',n),n
  elif n.endswith('/'):
   assert n in {'assets/','assets/mb_wayfinder/','assets/mb_wayfinder/lang/','assets/mb_wayfinder/textures/','wayfinder/','wayfinder/mixin/','META-INF/'},n
  else:assert n in resources or n in ('META-INF/MANIFEST.MF','LICENSE'),n
 for n in allowed:assert n+'.class' in names,n
 for n in resources:assert z.read(n)==(P('res')/n).read_bytes(),n
 meta=json.loads(z.read('fabric.mod.json'))
 assert meta['version']=='1.9.5'
 assert meta['license']=='MIT' and z.read('LICENSE')==P('LICENSE').read_bytes()
 assert 'wayfinder/mixin/AuctionMixin.class' in names and 'wf-mixins.json' in names
 assert 'wayfinder/mixin/QuestSoundMixin.class' in names and 'QuestSoundMixin' in json.loads(z.read('wf-mixins.json'))['client']
 assert not any('surface-v2' in k or 'journal-' in k for k in names)
 assert len(gzip.decompress(z.read('wf-relief.gz')))==1624*1420*2
 for key,dims in [('codex_items',(1024,1056)),('codex_faces',(1280,704)),('world',(1624,1420)),('ridge',(3840,2688)),('region',(960,672)),('wardenfall',(2112,1632)),('symbols',(256,128)),('enchants',(593,368))]:
  png=z.read('assets/mb_wayfinder/textures/'+key+'.png')
  assert hashlib.sha256(png).hexdigest()==textures[key],key
  assert png[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',png[16:24])==dims,key
 assert meta['entrypoints']=={'client':['wayfinder.Wayfinder']}
 for item in ['wf-places.tsv','wf-ground.gz','wf-timers.tsv','wayfinder/Wayfinder.class','assets/mb_wayfinder/textures/world.png']:assert item in names
 places={r[0]:r for r in csv.reader(io.StringIO(z.read('wf-places.tsv').decode()),delimiter='\t')}
 assert {key for key in places if key.startswith("pvp:")}=={f"pvp:{n}" for n in range(1,8)}
 assert len(places)==386 and sum(r[1]=='skull' for r in places.values())==30 and all(r[1]!='lead' for r in places.values())
 assert len(gzip.decompress(z.read('wf-tint.gz')))==1624*1420*3
 rows=list(csv.DictReader(csvfile.open(encoding='utf-8-sig')))
 assert len({r['WikiID'] for r in rows})==len(rows)==30
 for r in rows:
  assert [float(n) for n in places[r['Pin']][3:6]]==[float(r['X'])+.5,float(r['Y']),float(r['Z'])+.5]
 print('Validated',len(names),'JAR entries and',len(places),'destinations')
shutil.copy2(jar,out/jar.name)
release=out/'Wayfinder-1.9.5-Community.zip'
source=out/'Wayfinder-1.9.5-Source.zip'
with zipfile.ZipFile(release,'w',zipfile.ZIP_DEFLATED) as z:
 for f in (jar,notes,csvfile,P("LICENSE")):z.write(f,f.name)
 z.writestr('SHA256.txt',hashlib.sha256(jar.read_bytes()).hexdigest()+'  '+jar.name+'\n')
with zipfile.ZipFile(source,'w',zipfile.ZIP_DEFLATED) as z:
 for name in sources:z.write(name)
 z.write('Build.ps1');z.write(notes);z.write('LICENSE')
 z.writestr('BUILD.txt',r"""Extract the source, then open PowerShell in this folder on Windows.
Start Minecraft 26.4.1 with Prism, Fabric Loader 0.20.1, Java 25 and Fabric API 0.170.0+26.4.1 once to populate local dependencies.
Run the following with the path to that instance's Fabric API JAR.

.\Build.ps1 -FabricApi "C:\path\to\fabric-api-0.170.0+26.4.1.jar"

Use -Prism and -Jdk to override the default Prism data and JDK directories.
Add -Benchmark to include the offline performance comparison workloads.
The build uses local dependencies, creates a new build directory and runs the offline checks against the compiled JAR.
The map assets are ready to use. Optional offline rebuild commands from the source folder
java -Xmx1100m tools/Bake.java path/to/ground.BbN-uhSk.bin
java tools/Glyphs.java
The first command requires the original MineBounds public ground binary including the color plane.
The final Wayfinder-1.9.5.jar is copied beside Build.ps1. Game and Fabric binaries are not bundled.
""")
for f in [release,source]:
 with zipfile.ZipFile(f) as z:
  assert z.testzip() is None and z.read('LICENSE')==P('LICENSE').read_bytes()
  audit(z);print(f.name,len(z.namelist()),f.stat().st_size)

downloads=[out/jar.name,release,source]
(out/'SHA256SUMS.txt').write_text(''.join(
 hashlib.sha256(f.read_bytes()).hexdigest()+'  '+f.name+'\n' for f in downloads),encoding='ascii')
