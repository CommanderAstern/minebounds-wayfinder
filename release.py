import zipfile, json, csv, shutil, io, hashlib
from pathlib import Path as P
import argparse
parser=argparse.ArgumentParser(description="Package and validate the Wayfinder release.")
parser.add_argument('--out', type=P, default=P('dist'))
out=parser.parse_args().out
out.mkdir(parents=True, exist_ok=True)
jar=P('Wayfinder-1.6.8.jar')
notes=P('README.txt')
csvfile=P('MineBounds-Skulls.csv')
def audit(z):
 for key in z.namelist():
  assert all(k not in key.lower() for k in ['settings.properties','companion.json','survey.gz','strata','tokens','link/','displaylog','session','accounts','options.txt','private-map','logs/','..']),key
  b=z.read(key)
  assert all(k not in b.lower() for k in [b'c:\\users\\',b'127.0.0.1',b'java/net/socket',b'java/net/http',b'strata guide',b'companion.json',b'httpclient']),key
with zipfile.ZipFile(jar) as z:
 assert z.testzip() is None
 audit(z)
 names=z.namelist()
 assert all(n.startswith(('wayfinder/','assets/mb_wayfinder/','META-INF/','wf-')) or n in ('assets/','fabric.mod.json') for n in names)
 meta=json.loads(z.read('fabric.mod.json'))
 assert meta['version']=='1.6.8'
 assert 'wayfinder/mixin/AuctionMixin.class' in names and 'wf-mixins.json' in names
 assert 'wayfinder/mixin/QuestSoundMixin.class' in names and 'QuestSoundMixin' in json.loads(z.read('wf-mixins.json'))['client']
 assert not any('surface-v2' in k or 'journal-' in k for k in names)
 from PIL import Image
 import gzip
 assert len(gzip.decompress(z.read('wf-relief.gz')))==1624*1420*2
 for key,dims in [('world',(1624,1420)),('ridge',(3840,2688)),('region',(960,672)),('wardenfall',(2112,1632)),('symbols',(256,128)),('enchants',(593,368))]:
  img=Image.open(io.BytesIO(z.read('assets/mb_wayfinder/textures/'+key+'.png')))
  assert img.size==dims
  img.verify()
 assert meta['entrypoints']=={'client':['wayfinder.Wayfinder']}
 for item in ['wf-places.tsv','wf-ground.gz','wf-timers.tsv','wayfinder/Wayfinder.class','assets/mb_wayfinder/textures/world.png']:assert item in names
 places={r[0]:r for r in csv.reader(io.StringIO(z.read('wf-places.tsv').decode()),delimiter='\t')}
 assert len(places)==379 and sum(r[1]=='skull' for r in places.values())==30 and all(r[1]!='lead' for r in places.values())
 assert len(gzip.decompress(z.read('wf-tint.gz')))==1624*1420*3
 rows=list(csv.DictReader(csvfile.open(encoding='utf-8-sig')))
 assert len({r['WikiID'] for r in rows})==len(rows)==30
 for r in rows:
  assert [float(n) for n in places[r['Pin']][3:6]]==[float(r['X'])+.5,float(r['Y']),float(r['Z'])+.5]
 print('Validated',len(names),'JAR entries and',len(places),'destinations')
shutil.copy2(jar,out/jar.name)
release=out/'Wayfinder-1.6.8-Community.zip'
source=out/'Wayfinder-1.6.8-Source.zip'
with zipfile.ZipFile(release,'w',zipfile.ZIP_DEFLATED) as z:
 for f in (jar,notes,csvfile):z.write(f,f.name)
 z.writestr('SHA256.txt',hashlib.sha256(jar.read_bytes()).hexdigest()+'  '+jar.name+'\n')
with zipfile.ZipFile(source,'w',zipfile.ZIP_DEFLATED) as z:
 for d in ['src','res','tests','tools']:
  for f in P(d).rglob('*'):
   if f.is_file():z.write(f)
 z.write('Build.ps1');z.write(notes)
 z.writestr('BUILD.txt',r"""Extract the source, then open PowerShell in this folder on Windows.
Start Minecraft 26.4.1 with Prism, Fabric Loader 0.20.1, Java 25 and Fabric API 0.170.0+26.4.1 once to populate local dependencies.
Run the following with the path to that instance's Fabric API JAR.

.\Build.ps1 -FabricApi "C:\path\to\fabric-api-0.170.0+26.4.1.jar"

Use -Prism and -Jdk to override the default Prism data and JDK directories.
The build uses local dependencies, creates a new build directory and runs the offline checks against the compiled JAR.
The map assets are ready to use. Optional offline rebuild commands from the source folder
java -Xmx1100m tools/Bake.java path/to/ground.BbN-uhSk.bin
java tools/Glyphs.java
The first command requires the original MineBounds public ground binary including the color plane.
The final Wayfinder-1.6.8.jar is copied beside Build.ps1. Game and Fabric binaries are not bundled.
""")
for f in [release,source]:
 with zipfile.ZipFile(f) as z:
  assert z.testzip() is None
  audit(z);print(f.name,len(z.namelist()),f.stat().st_size)
