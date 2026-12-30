import sys,json,zipfile
from pathlib import Path
sys.path.insert(0,'work')
from hear import *
v=Path('work/v9')
dest=v/'sounds'
dest.mkdir(exist_ok=True)
old=zipfile.ZipFile('../the-presence/outputs/Presence-Bridge-0.8.0.jar')
sounds=json.loads(old.read('assets/presence_bridge/sounds.json'))
for i in range(73,148):
 x,s=sf.read(v/f'{i}.wav')
 assert s==22050
 idx=np.flatnonzero(abs(x)>0.007)
 assert len(idx)>500
 x=x[max(0,idx[0]-2200):idx[-1]+3500]
 x/=max(abs(x))
 for name,rate in [('a',.81),('b',.97)]:
  t=np.arange(0,len(x)-1,rate)
  y=np.interp(t,np.arange(len(x)),x)
  if name=='a':
   y=np.tanh(1.7*y+.45*np.interp(t*.982,np.arange(len(x)),x))
  else:
   y=y-.5*np.convolve(y,np.ones(10)/10,'same')
   y+=.22*np.interp(t*1.013,np.arange(len(x)),x)
  y[:250]*=np.linspace(0,1,250)
  y[-400:]*=np.linspace(1,0,400)
  z=np.pad(y,(0,10000))
  for d,gain in [(530,.17),(1600,.13),(2900,.09),(5800,.06),(8400,.03)]:z[d:d+len(y)]+=gain*y
  z*=min(.85/max(abs(z)),.105/np.std(z))
  key=name+str(i)
  f=dest/(key+'.ogg')
  with sf.SoundFile(f,'w',s,1,subtype='VORBIS') as o:
   for j in range(0,len(z),4096):o.write(z[j:j+4096])
  decoded,sr=sf.read(f)
  assert len(decoded)==len(z) and np.max(abs(decoded))<1 and np.std(decoded)>.015
  sounds[key]={'sounds':['presence_bridge:'+key]}
(v/'sounds.json').write_text(json.dumps(sounds),'utf8')
print(len(sounds))
