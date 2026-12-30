import sys
sys.path.insert(0,'work')
from build4 import *
import tomllib
v=Path('work/v9')
old=Path('../the-presence/outputs/Presence-Bridge-0.8.0.jar')
out=Path('outputs/Presence-Bridge-0.9.0.jar')
game=g.parents[1]/'The Presence Test - 0.4.0/minecraft'
target=game/'mods'/old.name
assert target.read_bytes()==old.read_bytes()
assert not (game/'mods'/out.name).exists()
with zipfile.ZipFile(old) as z,zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as new:
 for n in z.namelist():
  if n.endswith('.class') or n.endswith('sounds.json'):continue
  content=z.read(n)
  if n=='META-INF/mods.toml':content=content.replace(b'0.8.0',b'0.9.0')
  new.writestr(n,content)
 for f in (v/'classes').rglob('*.class'):new.write(f,f.relative_to(v/'classes').as_posix())
 new.write(v/'sounds.json','assets/presence_bridge/sounds.json')
 for f in (v/'sounds').glob('*.ogg'):new.write(f,'assets/presence_bridge/sounds/'+f.name)
with zipfile.ZipFile(out) as z:
 assert not z.testzip() and len(set(z.namelist()))==len(z.namelist())
 assert tomllib.loads(z.read('META-INF/mods.toml').decode())['mods'][0]['version']=='0.9.0'
 assert json.loads(z.read('pack.mcmeta'))['pack']['pack_format']==15
 root='assets/presence_bridge/'
 sounds=json.loads(z.read(root+'sounds.json'))
 ids=[0,1,2,4,5,6,7,8,9,10]+list(range(73,148))
 assert set(sounds)=={v+str(i) for v in ['a','b'] for i in ids}
 for name,entry in sounds.items():
  assert entry['sounds']==['presence_bridge:'+name]
  assert z.read(root+'sounds/'+name+'.ogg').startswith(b'OggS')
 assert all('ru/presence/bridge/'+s+'.class' in z.namelist() for s in ['Presence','Shared','Figure','Dialogue','Speech','Hunt','Presence$Client'])
 print('Jar',out.stat().st_size,len(sounds))
backup=game.parent/'presence-backups'
backup.mkdir(exist_ok=True)
assert not (backup/old.name).exists()
assert not subprocess.check_output(['powershell','-NoProfile','-Command','Get-Process | Where-Object {$_.ProcessName -in "java","javaw"} | Select-Object -ExpandProperty Id']).strip()
savecopy=backup/'worlds-before-0.9.0.zip'
if not savecopy.exists():
 with zipfile.ZipFile(savecopy,'x',zipfile.ZIP_DEFLATED) as z:
  for f in (game/'saves').rglob('*'):
   if f.is_file():z.write(f,f.relative_to(game).as_posix())
with zipfile.ZipFile(savecopy) as z:assert not z.testzip()
tmp=game/'mods'/(out.name+'.tmp')
shutil.copyfile(out,tmp)
assert tmp.read_bytes()==out.read_bytes()
target.rename(backup/old.name)
try:tmp.rename(game/'mods'/out.name)
except:
 (backup/old.name).rename(target)
 raise
assert (game/'mods'/out.name).read_bytes()==out.read_bytes()
print('Installed',out.name)
