"""Compile the local Codex design export to the offline client index.
Run with the export directory (data.json and both MineBounds wiki WebP sheets).
No client texture bytes, file paths, account data or personal inventory details are imported.
"""
import sys,json,gzip,re,collections
from pathlib import Path
from PIL import Image

root=Path(sys.argv[1])
src=json.loads((root/'data.json').read_text(encoding='utf8'))
items,icons=src['items'],src['icons']
out=Path(__file__).resolve().parents[1]/'res'
# Offline item summaries and attributes keyed by display name, including card rarity.
# Public references: https://minebounds.com/wiki/items, /wiki/mines and /wiki/shops. Client observations supplement missing details.
extra=json.loads(Path(__file__).with_name('item_info.json').read_text(encoding='utf8'))
for name,info in extra['supplements'].items():
 assert name not in items
 items[name]=dict(type='Info',**info)
assert set(extra['items'])=={n for n,v in items.items() if v['type']!='Profile'}
for name,recipe in extra['recipes'].items():
 a=items[name]
 assert a['type']=='Info' and all(m in items and q>0 for m,q in recipe['needs'])
 a.update(type='Craft',**recipe)
for name,target,size in [('icons','codex_items',(1024,1056)),('pictures','codex_faces',(1280,704))]:
 with Image.open(root/(name+'.webp')) as image:
  assert image.size==size
  image.save(out/'assets/mb_wayfinder/textures'/(target+'.png'))

tables=[('C-136',53,117,341),('Bjorn',77,117,243),('Ruth',-13,120,191),('Amethyst Forest',309,64,547),('Wetlands',-383,55,652),('Coast',-582,51,895),('Desert',-317,99,-329),('Deadlands gate',-564,93,-302)]
def money(v):
 return f"{v:,}" if isinstance(v,int) else str(v)
def mobname(n):
 return n+' · Mob' if n+' · Mob' in items else n
def join(*values):
 return ' · '.join(str(k) for k in values if k)
def row(label,info='',cost='',target=None,amount=0):
 rows.append(dict(label=label,info=info,cost=cost,target=(label if label in items else '') if target==None else target,amount=amount))
def loc(label,x,y,z,detail=''):
 spots.append(dict(label=join(label,detail),x=x,y=y,z=z))
def offer(v):
 if 'level' in v:return join('Shop level '+str(v['level']),'Max '+str(v['stock']))
 return join('Qty '+str(v['qty']) if v['qty']>1 else '',v.get('extra'))
def price(v):
 return money(v['price'])+' '+v['currency'].lower()
def addplaces(a):
 for point in a.get('places',[]):loc(*point)

index=[]
mb01=set()
for name,a in items.items():
 section=a.get('section','Items')
 t=a['type'];kind=a['kind']
 group=a.get('group','')
 heading=dict(Vendor='Shop',Info='Item',Craft='Recipe',Mine='Mines',Shop='Shop',Drops='Drops',Profile=section)[t]
 tags=[kind,group,a.get('rarity',''),*a.get('regions',[]),*a.get('mobs',[])]
 rows=[];spots=[];note=a.get('note','')
 sub=join(a.get('rarity'),kind)
 icon=-1;vanilla=''
 if name in icons:
  x,y=icons[name];icon=x+y*32
 elif 'vanilla' in a:vanilla=a['vanilla']
 elif 'portrait' in a:icon=a['portrait']
 else:
  assert a.get('texture')
  vanilla=name.split(' · ')[0].lower().replace(' ','_')
  assert re.fullmatch('[a-z0-9_]+',vanilla)
 if t=='Profile':
  addplaces(a)
  if section=='NPCs':
   sub=join(kind,next(iter(a.get('regions',[])),''))
   for v in a['lines']:
    row(v['n'],offer(v),price(v))
  else:
   sub=join(kind,group)
   for v in a['lines']:row(v['n'],'Mob drop',v['rate'])
 elif t=='Craft':
  sub=join(group,'Makes '+str(a['qty']),a.get('time'),'Combat '+str(a['level']) if a.get('level') else '')
  if 'station' in a:
   row('Boomer','Mine bomb crafting');addplaces(items['Boomer'])
  else:
   for n,x,y,z in tables:loc('Runed table',x,y,z,n)
  for n,q in a['needs']:row(n,'Ingredient' if n!='Gems' else 'Crafting fee','',amount=q)
 elif t in ('Vendor','Shop'):
  npc=a['npc'];tags.extend([npc,items[npc]['kind']])
  sub=join(npc,kind)
  addplaces(items[npc])
  row(npc,items[npc]['kind'],'Shop stock')
  if t=='Shop':
   row('Gems','Per order · Qty '+str(a['qty']),'',amount=a['price'])
   for n,q in a['needs']:row(n,'Material','',amount=q)
  else:
   for v in a['offers']:
    row('Qty '+str(v['qty']),v.get('extra',''),price(v))
    if 'level' in v:
     row('Shop level','Unlock at Sawyer',str(v['level']))
     row('Max stock','Personal supply',str(v['stock']))
     row('Full refill','Empty to full at unlock level',v['refill'])
   if npc=='Melanie':note=items[npc]['note']
 elif t=='Mine':
  sub=join(kind,a['range']+' gems')
  for p,x,y,z,rank in a['places']:
   loc(p,x,y,z,rank)
   row(rank,p,'Ultra rare' if rank[5:] in a['rare'] else 'Map','@'+str(len(spots)-1))
 elif t=='Drops':
  for m,r,camps in a['drops']:
   dest=mobname(m)
   row(m,'Level '+camps[0][4],r,dest if dest in items else '')
   for camp,x,y,z,lvl in camps:loc(camp,x,y,z,m)
  for v in a.get('offers',[]):row(v['npc'],'Also sold by',price(v))
 if t!='Profile':
  for m in a.get('mobs',[]):
   if t!='Drops' and mobname(m) in items: row(m,'Mob drop','',mobname(m))
  if a.get('pack'):
   row('Rogue Banker','Base payout',money(a['bank'])+' gems')
   for n in ['Card Pack','Rare Card Pack','Ultra Rare Card Pack']: row(n,'Card source')
  if a.get('cards'):note=join(str(a['cards'])+' cards','Treasure maps and Battle Pass rewards')
  for place in a.get('special',[]):row(place,'Special mine','','')
  if 'special' in a and not spots:heading='Mines'
 facts=[]
 if t!='Profile':
  note,*facts=extra['items'][name]
  assert note.strip() and facts and all(v.strip() for v in facts)
  if not rows:
   for fact in facts:
    if fact.startswith(('Source · ','Unlock · ','Boss loot · ','Trap catch · ','Loot · ','Dropped by · ','Blacksmith · ','Hubert · ','Mix · ')):
     label,value=fact.split(' · ',1)
     row(label,value,'','')
   if not rows:row('Item information','Select Info for full details','','')
 entry=dict(name=name,tab=['Items','NPCs','Mobs'].index(section),category=group if t=='Profile' else heading,sub=sub,note=note,tags=' '.join(tags),icon=icon,vanilla=vanilla,rows=rows,spots=spots,facts=facts)
 if a.get('pack'):
  # Individual cards have a printed collector number. Packs have a card count instead.
  match=re.fullmatch(r'Set One · ([0-9]{2})/67',facts[0])
  assert match,name
  number=int(match[1])
  assert number not in mb01,name
  mb01.add(number)
  label=match[1]+'/67 MB01'
  entry['mb01']=number
  entry['sub']=join(label,kind)
  facts[0]=join('Set One',label)
 index.append(entry)
assert mb01==set(range(1,68))
assert len(index)==1387 and not any('data:image' in str(i) for i in index)
(out/'wf-codex.gz').write_bytes(gzip.compress(json.dumps(index,ensure_ascii=False,separators=(',',':')).encode(),mtime=0))
print(collections.Counter(e['category'] for e in index))
