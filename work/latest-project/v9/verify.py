import sys
sys.path.insert(0,'work')
from build4 import *
v=Path('work/v9')
(v/'lines.txt').write_text('\n'.join(json.loads(Path('../the-presence/work/v8/lines.json').read_text('utf8'))),'utf8')
subprocess.run([java,'-jar',w/'ecj.jar','-proc:none','-17','-encoding','UTF-8','-d',v/'test','-cp',v/'classes',v/'check.java'],check=True)
subprocess.run([java,'-ea','-cp',str(v/'test')+';'+str(v/'classes'),'ru.presence.bridge.Verify'],check=True,timeout=25)
