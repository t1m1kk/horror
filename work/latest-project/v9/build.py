from pathlib import Path
import sys,subprocess,zipfile,json,os,shutil
sys.path.insert(0,'work')
from build4 import *
v=Path('work/v9')
old=Path('../the-presence/work/v8')
src=v/'src'
src.mkdir(exist_ok=True)
for f in old.glob('*.java'):shutil.copyfile(f,src/f.name)
def edit(name,fn):
 p=src/(name+'.java')
 p.write_text(fn(p.read_text('utf8')),'utf8')
def client(s):
 s=s.replace('Speech.stop();','stopVoice();')
 s=s[:s.index('  static void speak(')]+(v/'commands.txt').read_text('utf8').replace('m_7416_','m_6992_')+s[s.index('  static LiteralArgumentBuilder'): ]
 s=s.replace('   var modes=', '   commands(root);\n   var modes=')
 s=s.replace('testing=enabled;', 'testing=enabled;\n   clearPreview();')
 s=s.replace('testing=false;', 'testing=false;\n   clearPreview();')
 s=s.replace('if(!testing && mc.f_91080_', 'if(preview)updatePreview();\n   if(!testing && mc.f_91080_')
 s=s.replace('if(!mc.m_91302_())stopVoice();','if(!mc.m_91302_())stopVoice();')
 s=s.replace('   if(!mode().equals("voice"))print("§8… §7"+line);','''   if(mode().equals("silent"))return;
   boolean audio=mode().equals("voice") || (mode().equals("mixed") && (testing || random.nextBoolean()));
   if(!audio || testing || volume(Minecraft.m_91087_())<=0)print("§8… §7"+line);
   if(audio && volume(Minecraft.m_91087_())>0)speak(id,voice());
  }
  static void unused(int id){
   String line=Dialogue.line(id);''')
 s=s[:s.index('  static void unused(')]+s[s.index('  static void deliver('):]
 s=s.replace('if(window==0 && (mute>0 || topic.equals("other") || random.nextInt(100)>=(topic.equals("call")?55:38)))return;', 'if(window==0 && (mute>0 || topic.equals("other") || random.nextInt(100)>=(topic.equals("call")?9:4)))return;').replace('random.nextInt(100)>=80','random.nextInt(100)>=18').replace('if(++turns>=4','if(++turns>=2').replace('mute=120+random.nextInt(181);','mute=900+random.nextInt(1501);').replace('Math.min(240,Math.max','Math.min(2400,Math.max')
 s=s.replace('if(topic.equals("skip"))','if(topic.equals("skip") || topic.equals("other"))')
 s=s[:s.index('   if(topic.equals("other")){')]+s[s.index('   Map<String,Object> request='):]
 s=s.replace('   Map<String,Object> request=', '   if(choices.isEmpty()){busy.set(false);return;}\n   Map<String,Object> request=')
 s=s.replace('if(!testing && ("presence/8 silent".equals(reply) || turn.topic.equals("other")))return;', 'if(!testing && ("presence/8 silent".equals(reply) || turn.topic.equals("other")))return;')
 s=s.replace('   if(!active(mc) || (won() && !testing)){','   if(!active(mc) || (won() && !testing)){')
 s=s.replace('if(value.equals("silent")){stopMic();resetConversation();Figure.clear();}', 'if(value.equals("silent")){stopMic();resetConversation();clearPreview();}')
 s=s.replace('if(!active(mc) || (won() && !testing)){\n    if(mc.m_91104_())stopVoice();','if(!active(mc) || (won() && !testing)){\n    if(mc.m_91104_())stopVoice();')
 s=s.replace('if(!active(mc) || (won() && !testing)){\n    if(mc.m_91104_())stopVoice();','if(!active(mc) || (won() && !testing)){\n    if(mc.m_91104_())stopVoice();')
 s=s.replace('   if(!testing && mc.f_91080_==null && encounter>0)render(mc);','   if(!testing && mc.f_91080_==null && encounter>0)render(mc);')
 s=s.replace('   testing=enabled;', '''   if(enabled && (Minecraft.m_91087_().m_91092_()==null || Minecraft.m_91087_().m_91092_().m_6992_())){
    print("[Presence] Тест доступен только в закрытом одиночном мире.");
    return 0;
   }
   testing=enabled;''')
 s=s.replace('   if(shared && ticks%20==0)', '   if(testing && (mc.m_91092_()==null || mc.m_91092_().m_6992_()))test(false);\n   if(shared && ticks%20==0)')
 s=s.replace('   if(!audio || testing || volume(Minecraft.m_91087_())<=0)', '   if(!audio || testing || volume(Minecraft.m_91087_())<=0)')
 s=s.replace('   if(audio && volume(Minecraft.m_91087_())>0)speak(id,voice());','   if(audio && volume(Minecraft.m_91087_())>0)speak(id,voice());')
 s=s.replace('   if(!mode().equals("chat")){\n    stopVoice();','   if(!mode().equals("chat")){\n    stopVoice();')
 s=s.replace('if(!mode().equals("voice"))print("§8… §7"+clip.text());','if(mode().equals("chat"))print("§8… §7"+clip.text());')
 s=s.replace('   if(!mode().equals("chat")){\n    if(microphone!=null)', '   if(!mode().equals("chat")){\n    stopVoice();\n    if(microphone!=null)')
 s=s.replace('   Speech.play(-1,Relay.restore', '   stopVoice();\n   Speech.play(-1,Relay.restore')
 s=s.replace('   if(testing && pending.size()>=24)', '   if(testing && pending.size()>=24)')
 s=s.replace('if(!testing && mc.f_91080_==null && encounter>0)render(mc);','if(!testing && mc.f_91080_==null && encounter>0)render(mc);')
 return s
edit('Presence',client)
edit('Figure',lambda s:s.replace('|| Presence.Client.testing)return;','|| (Presence.Client.testing && !Presence.Client.preview))return;'))
edit('Microphone',lambda s:s.replace('мост 6','мост 8'))
def speech(s):
 s=s.replace(' static void play(int id,byte[] recording,boolean whisper,float gain,Runnable failed){',''' static void say(String text,boolean whisper,float gain,Runnable failed){
  long token=session;
  worker.execute(()->{
   if(token!=session)return;
   try{
    byte[] pcm=color(generate(text),whisper);
    if(token==session)play(-1,pcm,whisper,gain,failed);
   }catch(Exception e){if(token==session)failed.run();}
  });
 }
 static void play(int id,byte[] recording,boolean whisper,float gain,Runnable failed){''')
 s=s.replace('readNBytes(320000)','readNBytes(640000)').replace('pcm.length>=320000','pcm.length>=640000')
 return s
edit('Speech',speech)
edit('Dialogue',lambda s:s.replace('.*(сколько|крафт','.*(сколько|помож|подскажи|как приготовить|как пройти|как добыть|где найти|что делать|что такое|который час|как дела|крафт'))
def server(s):
 s=s.replace('()->"8"','()->"9"').replace('("8"::equals)','("9"::equals)')
 s=s.replace(' final Hunt hunt;', ' final Hunt hunt;\n'+(v/'danger.txt').read_text('utf8'))
 s=s.replace('  ticks++;','''  ticks++;
  if(dangerDelay>0)dangerDelay--;
  if(explosive!=null && (!playing(target) || explosive.m_213877_()))cancelCharge();''')
 s=s.replace('  if(game!=null)game.save();','  if(game!=null){game.cancelCharge();game.save();}')
 s=s.replace('  state.setProperty("seals"', '  state.setProperty("dangerDelay",String.valueOf(dangerDelay));\n  state.setProperty("seals"')
 s=s.replace('  hunt=new Hunt(', '  dangerDelay=Math.max(0,number(state,"dangerDelay"));\n  hunt=new Hunt(')
 s=s.replace('  if(result==Hunt.WON || result==Hunt.BURST', '''  if(result==Hunt.WARN)threat(target);
  if(result==Hunt.WON || result==Hunt.END)cancelCharge();
  if(result==Hunt.BURST && explosive==null){
   for(ServerPlayer p:active){
    if(p.m_9236_()!=target.m_9236_())continue;
    double distance=Math.hypot(p.m_20185_()-hunt.x,p.m_20189_()-hunt.z);
    if(distance<4.5 && Math.abs(p.m_20186_()-hunt.y)<3 && visible(p,p.m_146892_(),point))
     p.m_6469_(p.m_9236_().m_269111_().m_269425_(),(float)(12-2*distance));
   }
  }
  if(result==Hunt.WON || result==Hunt.BURST''')
 s=s.replace('  if(!active.contains(target)){','  if(!active.contains(target)){\n   cancelCharge();')
 s=s.replace('  if(Math.abs(target.m_20186_()-hunt.y)>6){','  if(Math.abs(target.m_20186_()-hunt.y)>6){\n   cancelCharge();')
 s=s.replace('  if(players.isEmpty())return;', '  if(players.isEmpty()){Shared game=games.get(server);if(game!=null)game.cancelCharge();return;}')
 s=s.replace('  if(hunt.age==0){','  if(hunt.age==0){\n   if(explosive!=null)return;')
 s=s.replace('  if(result==Hunt.WARN)threat(target);','  if(result==Hunt.WARN)threat(target);')
 return s
edit('Shared',server)
cp+=os.pathsep+os.pathsep.join(str(next(lib.rglob(n))) for n in ['netty-buffer-*.jar','netty-common-*.jar','guava-31*.jar','forgespi-*.jar','joml-*.jar','fastutil-*.jar','lwjgl-3.3.1.jar'])
classes=v/'classes'
subprocess.run([java,'-jar',w/'ecj.jar','-proc:none','-17','-encoding','UTF-8','-d',classes,'-cp',cp,*src.glob('*.java')],check=True)
print('OK')
