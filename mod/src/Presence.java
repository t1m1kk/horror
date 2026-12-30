package ru.presence.bridge;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
@Mod("presence_bridge")
public final class Presence {
 public Presence(){Shared.register();}
 @Mod.EventBusSubscriber(modid="presence_bridge",value=Dist.CLIENT)
 public static final class Client {
  static final AtomicBoolean busy=new AtomicBoolean();
  static final Path cfg=Path.of("config","presence-bridge");
  static final Properties prefs=read(cfg.resolve("settings.properties"));
  static Properties mem;
  static Path world;
  static int ticks,mute;
  static long generation;
  static final Random random=new Random();
  static Properties read(Path p){
   Properties a=new Properties();
   if(Files.isRegularFile(p))try(var in=Files.newInputStream(p)){a.load(in);}catch(Exception e){a.clear();}
   return a;
  }
  static boolean save(Properties a,Path p){
   try{
    Files.createDirectories(p.getParent());
    Path tmp=Files.createTempFile(p.getParent(),"presence",".tmp");
    try(var out=Files.newOutputStream(tmp)){a.store(out,"Presence");}
    Files.move(tmp,p,StandardCopyOption.REPLACE_EXISTING);return true;
   }catch(Exception e){return false;}
  }
  static String mode(){return prefs.getProperty("mode","mixed");}
  static String voice(){return prefs.getProperty("voice","a");}
  static void print(String s){Minecraft.m_91087_().f_91065_.m_93076_().m_93785_(Component.m_237113_(s));}
  static SimpleSoundInstance playing;
  static void stopVoice(){
   Speech.stop();
   if(playing!=null)Minecraft.m_91087_().m_91106_().m_120399_(playing);
   playing=null;
  }
  static void speak(int index,String v){
   stopVoice();
   if(microphone!=null)microphone.quietUntil=System.nanoTime()+8500000000L;
   var event=SoundEvent.m_262824_(new ResourceLocation("presence_bridge",v+index));
   playing=SimpleSoundInstance.m_119755_(event,1f,1f);
   Minecraft.m_91087_().m_91106_().m_120367_(playing);
  }
  static boolean preview;
  static boolean approach;
  static boolean disguise;
  static double px,py,pz;
  static int previewAge;
  static void clearPreview(){
   preview=approach=disguise=false;
   Figure.clear();
  }
  static boolean canTest(){
   var mc=Minecraft.m_91087_();
   return testing && active(mc) && mc.m_91092_()!=null && mc.f_91073_.m_6907_().size()==1 && !mc.m_91092_().m_6992_();
  }
  static int preview(String op){
   if(!canTest()){print("[Presence] В одиночном мире включите /presence test on и выберите режим звука или чата.");return 0;}
   var p=Minecraft.m_91087_().f_91074_;
   if(op.equals("clear")){clearPreview();stopVoice();return 1;}
   if(op.equals("fear")){
    Minecraft mc=Minecraft.m_91087_();
    String own=p.m_36316_().getName();
    String other=null;
    for(var pl:mc.f_91073_.m_6907_()){
     String name=pl.m_36316_().getName();
     if(!name.equals(own)){other=name;break;}
    }
    var clock=java.time.LocalTime.now();
    var fact=new Fear.Fact(own,other,Math.max(1,number("sessions",1)),number("deaths",0),Math.max(1,elapsed/60),
     clock.getHour(),clock.getMinute(),(int)Math.ceil(p.m_21223_()),(int)Math.floor(p.m_20186_()),
     mc.f_91073_.m_46462_(),other==null?1:2);
    say(new Shared.Say(Fear.nick(fact,random),Fear.text(fact,random),-1));
    return 1;
   }
   if(op.equals("line")){
    int id=73+random.nextInt(75);
    if(volume(Minecraft.m_91087_())<=0){print("[Presence] Проверьте общую громкость и громкость враждебных существ.");return 0;}
    speak(id,voice());
    return 1;
   }
   if(!preview || op.equals("spawn") || op.equals("approach")){
    double angle=Math.toRadians(p.m_146908_());
    double radius=op.equals("approach")?6:3;
    px=p.m_20185_()-Math.sin(angle)*radius;
    py=p.m_20186_();
    pz=p.m_20189_()+Math.cos(angle)*radius;
    preview=true;
    approach=false;
    if(op.equals("spawn"))disguise=false;
   }
   if(op.equals("approach"))approach=true;
   if(op.equals("copy"))disguise=true;
   if(op.equals("restore"))disguise=false;
   previewAge=0;
   updatePreview();
   return 1;
  }
  static void updatePreview(){
   var mc=Minecraft.m_91087_();
   if(!canTest()||++previewAge>2400){clearPreview();return;}
   var p=mc.f_91074_;
   double dx=p.m_20185_()-px,dz=p.m_20189_()-pz;
   double distance=Math.hypot(dx,dz);
   if(distance>26 || Math.abs(p.m_20186_()-py)>6){clearPreview();return;}
   boolean watching=false;
   var eye=p.m_146892_();
   var offset=new net.minecraft.world.phys.Vec3(px,py+1.6,pz).m_82546_(eye);
   if(offset.m_82526_(offset)>0.1 && p.m_20154_().m_82526_(offset.m_82541_())>.975){
    var hit=mc.f_91073_.m_45547_(new net.minecraft.world.level.ClipContext(eye,new net.minecraft.world.phys.Vec3(px,py+1.6,pz),
     net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
    watching=hit.m_6662_()==net.minecraft.world.phys.HitResult.Type.MISS;
   }
   if(!watching && previewAge%35==1){
    double angle=Math.toRadians(p.m_146908_()+70+random.nextInt(220));
    double radius=6+random.nextDouble()*7;
    double tx=p.m_20185_()-Math.sin(angle)*radius;
    double tz=p.m_20189_()+Math.cos(angle)*radius;
    if(Math.hypot(tx-px,tz-pz)>2.5){px=tx;py=p.m_20186_();pz=tz;}
   }
   if(!watching && distance>4.2 && distance<14){
    px+=dx/distance*.05;
    pz+=dz/distance*.05;
    py+=Math.max(-.1,Math.min(.1,p.m_20186_()-py));
   }
   if(previewAge%4==1){
    float angle=(float)Math.toDegrees(Math.atan2(-dx,dz));
    byte pose=watching?Hunt.STARE:Hunt.NO_POSE;
    Figure.update(new Shared.Scene(Hunt.MOVE,0,px,py,pz,angle,disguise?p.m_20148_():null,pose,Hunt.NO_ACT));
   }
   Figure.tick();
  }
  static final net.minecraft.client.KeyMapping menuKey=new net.minecraft.client.KeyMapping(
   "presence.menu",com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
   org.lwjgl.glfw.GLFW.GLFW_KEY_CAPS_LOCK,"key.categories.presence");

  @SubscribeEvent public static void keybinds(RegisterKeyMappingsEvent e){e.register(menuKey);}

  @SubscribeEvent public static void menuTick(TickEvent.ClientTickEvent e){
   if(e.phase!=TickEvent.Phase.END)return;
   Minecraft mc=Minecraft.m_91087_();
   if(mc==null || mc.f_91074_==null)return;
   while(menuKey.m_90859_())Panel.open();
  }
  static int check(){
   Minecraft mc=Minecraft.m_91087_();
   if(!busy.compareAndSet(false,true)){print("[Presence] Подождите завершения запроса.");return 0;}
   print("[Presence] Проверяю связь с ноутбуком…");
   CompletableFuture.supplyAsync(Probe::run).whenComplete((msg,err)->mc.execute(()->{
    busy.set(false);print("[Presence] "+(err==null?msg:"Ошибка проверки."));
   }));
   return 1;
  }
  static void commands(LiteralArgumentBuilder<CommandSourceStack> root){
   root.then(lit("menu").executes(c->{Panel.open();return 1;}));
   var debug=lit("debug");
   for(String op:List.of("spawn","approach","copy","restore","clear","line","fear"))
    debug.then(lit(op).executes(c->preview(op)));
   root.then(debug);
  }

  static LiteralArgumentBuilder<CommandSourceStack> lit(String word){return LiteralArgumentBuilder.literal(word);}
  static int option(String key,String value){
   if(value.equals("silent")){stopMic();resetConversation();clearPreview();} if(key.equals("mode"))stopVoice();
   prefs.setProperty(key,value);
   boolean ok=save(prefs,cfg.resolve("settings.properties"));
   print("[Presence] Режим "+mode()+" • голос "+voice().toUpperCase(Locale.ROOT)+(ok?"":" • не удалось сохранить"));
   return 1;
  }
  @SubscribeEvent public static void register(RegisterClientCommandsEvent e){
   var root=lit("presence").executes(c->{print("[Presence] "+mode()+" / "+voice()+" • /presence mode mixed|voice|chat|silent • /presence voice a|b • /presence sample a|b • /presence mic on|off • /presence test on|off");return 1;});
   root.then(lit("test").then(lit("on").executes(c->test(true))).then(lit("off").executes(c->test(false))));
   root.then(lit("mic").then(lit("list").executes(c->listInputs())).then(lit("use").then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<CommandSourceStack,Integer>argument("number",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0)).executes(c->selectInput(c.getArgument("number",Integer.class))))).then(lit("on").executes(c->mic(true))).then(lit("off").executes(c->mic(false))));
   root.then(lit("memory").then(lit("on").executes(c->memory(true))).then(lit("off").executes(c->memory(false))).then(lit("clear").executes(c->clearMemory())));
   root.then(lit("relay").then(lit("on").executes(c->relayMode(true))).then(lit("off").executes(c->relayMode(false))));
   commands(root);
   var modes=lit("mode");var voices=lit("voice");var samples=lit("sample");
   for(String m:List.of("silent","mixed","voice","chat"))modes.then(lit(m).executes(c->option("mode",m)));
   for(String v:List.of("a","b")){
    voices.then(lit(v).executes(c->option("voice",v)));
    samples.then(lit(v).executes(c->{speak(5,v);return 1;}));
   }
   e.getDispatcher().register(root.then(modes).then(voices).then(samples));
   e.getDispatcher().register(lit("presencecheck").executes(c->check()));
  }
  static int number(String key,int fallback){
   try{return Integer.parseInt(mem.getProperty(key));}catch(Exception e){return fallback;}
  }
  static void remember(){
   if(world==null)return;
   mem.setProperty("delay",Integer.toString(mute));
   save(mem,world);
  }
  static int encounter, sharedSeals;
  static byte lastAction;
  static double sx,sy,sz;
  static boolean shared;
  static boolean won(){return (shared?sharedSeals:number("seals",0))>=3;}
  static void sound(Minecraft mc,SoundEvent event,float volume,float pitch){
   mc.f_91073_.m_7785_(sx,sy,sz,event,net.minecraft.sounds.SoundSource.HOSTILE,volume,pitch,false);
  }
  static void scene(Shared.Scene msg){
   Minecraft mc=Minecraft.m_91087_();
   if(world==null || !shared || msg.seals()<0 || msg.seals()>3)return;
   sharedSeals=msg.seals();
   if(testing || !active(mc))return;
   if(msg.event()==Hunt.WAIT){
    if(won() && microphone!=null)stopMic();
    return;
   }
   sx=msg.x();sy=msg.y();sz=msg.z();
   if(msg.event()==Hunt.WON){
    Figure.clear();
    encounter=0;
    if(won()){resetConversation();stopMic();Quests.mark("seals");}
    show(switch(sharedSeals){case 1 -> 99;case 2 -> 128;default -> 130;});
    return;
   }
   if(msg.event()==Hunt.END){
    if(msg.action()==Hunt.VANISH){vanishFx(mc);Quests.mark("gaze");}
    encounter=0;
    Figure.clear();
    return;
   }
   if(mc.f_91074_.m_9236_()!=mc.f_91073_ || Math.abs(sy-mc.f_91074_.m_20186_())>16)return;
   if(msg.event()==Hunt.BURST){
    Figure.clear();
    encounter=0;
    sound(mc,net.minecraft.sounds.SoundEvents.f_11913_,.45f,.8f);
    mc.f_91073_.m_7106_(net.minecraft.core.particles.ParticleTypes.f_123813_,sx,sy+1,sz,0,0,0);
    return;
   }
   if(msg.event()==Hunt.APPEAR){
    Quests.mark("see");
    if(msg.mask()==null)sound(mc,net.minecraft.sounds.SoundEvents.f_12627_,.55f,.52f);
    if(remembering && !mode().equals("chat") && random.nextInt(3)!=0){
     Memory.Clip clip=clipFor(msg.mask());
     if(clip!=null){
      playback(clip);
      if(msg.mask()!=null && clip.pcm().length<=96000)Shared.channel.sendToServer(new Relay.Voice(Relay.compact(clip.pcm())));
     }
    }
   }
   if(msg.event()==Hunt.APPEAR)lastAction=Hunt.NO_ACT;
   if(msg.action()!=lastAction){
    lastAction=msg.action();
    if(msg.action()==Hunt.SWING){
     sound(mc,net.minecraft.sounds.SoundEvents.f_12316_,.8f,.9f);
     if(!mode().equals("chat") && random.nextBoolean())speakTopic("human");
    }
    if(msg.action()==Hunt.THROW){
     sound(mc,net.minecraft.sounds.SoundEvents.f_12520_,.85f,.88f);
     speakTopic("throw");
    }
   }
   if(msg.event()==Hunt.WARN)sound(mc,net.minecraft.sounds.SoundEvents.f_12512_,.65f,.85f);
   Figure.update(msg);
   encounter=12;
  }
  static void render(Minecraft mc){
   Figure.tick();
   encounter--;
   if(encounter>0 && encounter%4!=0)return;
   for(int i=0;i<5;i++){
    double height=random.nextDouble()*2.55;
    double width=height>2?.1:.19;
    mc.f_91073_.m_7106_(net.minecraft.core.particles.ParticleTypes.f_123762_,sx+random.nextGaussian()*width,sy+height,sz+random.nextGaussian()*width,0,.005,0);
   }
   if(encounter%4==0)mc.f_91073_.m_7106_(net.minecraft.core.particles.ParticleTypes.f_123746_,sx,sy+2,sz,0,0,0);
  }

  static final Memory recall=new Memory();
  static boolean remembering;
  static float volume(Minecraft mc){
   return mc.f_91066_.m_92147_(net.minecraft.sounds.SoundSource.MASTER)*mc.f_91066_.m_92147_(net.minecraft.sounds.SoundSource.HOSTILE);
  }
  static int memory(boolean on){
   if(world==null)return 0;
   remembering=on;
   if(on){
    recall.load(mem);
    print("[Presence] Память включена. Текст сохраняется в мире. Голос до выхода, двойник может повторить его другим игрокам.");
   }else{
    recall.clear();
    stopVoice();
    print("[Presence] Память выключена. Стереть сохранённые фразы — /presence memory clear");
   }
   return 1;
  }
  static int clearMemory(){
   if(world==null)return 0;
   recall.clear();
   recall.save(mem);
   stopVoice();
   resetConversation();
   remember();
   print("[Presence] Память о фразах очищена.");
   return 1;
  }
  static void playback(Memory.Clip clip){
   if(!remembering || clip==null || mode().equals("silent"))return;
   Quests.mark("voice");
   var mc=Minecraft.m_91087_();
   if(mode().equals("chat"))print("§8… §7"+clip.text());
   if(!mode().equals("chat")){
    stopVoice();
    if(microphone!=null)microphone.quietUntil=System.nanoTime()+clip.pcm().length*31250L+500000000L;
    Speech.play(clip.pcm(),.71f*volume(mc),()->mc.execute(()->{
     if(remembering && !mode().equals("silent"))print("§8… §7"+clip.text());
    }));
   }
   quiet=6;
  }
  static void hearCopy(byte[] audio){
   var mc=Minecraft.m_91087_();
   if(!active(mc) || testing || won() || encounter==0 || mode().equals("chat"))return;
   if(microphone!=null)microphone.quietUntil=System.nanoTime()+audio.length*125000L+500000000L;
   stopVoice();
   Speech.play(Relay.restore(audio),.7f*volume(mc),()->{});
  }

  static final java.util.Map<UUID,Memory.Clip> vault=new java.util.concurrent.ConcurrentHashMap<>();
  static Memory.Clip clipFor(UUID mask){
   if(mask==null)return recall.take();
   var mc=Minecraft.m_91087_();
   if(mc.f_91074_!=null && mask.equals(mc.f_91074_.m_20148_()))return recall.take();
   return vault.get(mask);
  }
  static void speakTopic(String topic){
   if(mode().equals("silent") || mode().equals("chat"))return;
   List<Integer> ids=Dialogue.bank.get(topic);
   if(ids==null || ids.isEmpty())return;
   show(ids.get(random.nextInt(ids.size())));
  }
  static void vanishFx(Minecraft mc){
   sound(mc,net.minecraft.sounds.SoundEvents.f_11850_,.55f,.7f);
   for(int i=0;i<36;i++)
    mc.f_91073_.m_7106_(net.minecraft.core.particles.ParticleTypes.f_123762_,
     sx+(random.nextDouble()-.5)*1.3,sy+random.nextDouble()*2.3,sz+(random.nextDouble()-.5)*1.3,0,.02,0);
  }
  static boolean hosting,guest;
  static long relaySession;
  static final AtomicBoolean relayBusy=new AtomicBoolean();
  static CompletableFuture<String> waiting;
  static long requestId;
  static int relayMode(boolean enabled){
   var mc=Minecraft.m_91087_();
   if(enabled && (mc.m_91092_()==null || !shared || !Probe.configured())){
    print("[Presence] Передача доступна хозяину мира с подключённым Alienware.");
    return 0;
   }
   hosting=enabled;
   relaySession++;
   print(enabled?"[Presence] Распознавание речи напарника через этот ПК включено.":"[Presence] Передача речи выключена.");
   return 1;
  }
  static void relay(Relay.Request msg){
   Minecraft mc=Minecraft.m_91087_();
   if(!hosting || !shared || mc.m_91092_()==null || !active(mc) || !relayBusy.compareAndSet(false,true))return;
   long seq=relaySession;
   CompletableFuture.supplyAsync(()->Relay.recognize(Relay.restore(msg.sound()))).whenComplete((text,error)->mc.execute(()->{
    relayBusy.set(false);
    if(seq!=relaySession || !hosting || !active(mc) || !shared)return;
    if(error==null && !text.isBlank()){
     vault.put(msg.guest(),new Memory.Clip(text,Relay.restore(msg.sound())));
     while(vault.size()>6)vault.remove(vault.keySet().iterator().next());
    }
    Shared.channel.sendToServer(new Relay.Answer(msg.token(),error==null?text:""));
   }));
  }
  static void relayReply(Relay.Reply msg){
   if(waiting!=null && msg.token()==requestId)waiting.complete(msg.text());
  }
  static String guestSpeech(byte[] data) throws Exception {
   var mc=Minecraft.m_91087_();
   CompletableFuture<String> result=new CompletableFuture<>();
   long session=micSession;
   mc.execute(()->{
    if(!guest || !shared || session!=micSession || !active(mc)){result.cancel(false);return;}
    requestId=random.nextLong();
    waiting=result;
    Shared.channel.sendToServer(new Relay.Upload(requestId,Relay.compact(data)));
   });
   return result.get(15,TimeUnit.SECONDS);
  }

  record Turn(String text,String topic,String action,boolean ambient){}
  static final Queue<Turn> pending=new ArrayDeque<>();
  static final Deque<String> history=new ArrayDeque<>();
  static final Map<String,Integer> habits=new HashMap<>();
  static String action="", previousTopic="", habit="";
  static int elapsed, quiet, window, nextScene, stationary, wounded, mining, last=-1, older=-1, turns;
  static int reaction, idle, sayTimer=1400;
  static String trigger="", previousAction="";
  static double lastY;
  static double x,z;
  static float health;
  static boolean testing, moving;
  static Microphone microphone;
  static long micSession;
  static Object currentServer;

  static void resetConversation(){
   generation++;
   pending.clear();
   history.clear();
   previousTopic="";
   window=0;
   turns=0;
   quiet=0;
   last=testing?-1:number("last",-1);
   older=-1;
  }
  static int test(boolean enabled){
   if(enabled && (Minecraft.m_91087_().m_91092_()==null || Minecraft.m_91087_().m_91092_().m_6992_())){
    print("[Presence] Тест доступен только в закрытом одиночном мире.");
    return 0;
   }
   testing=enabled;
   clearPreview();
   stopVoice();
   Figure.clear();
   encounter=0;
   resetConversation();
   print(enabled?"[Presence] Тест диалога до выхода из мира. /presence test off":"[Presence] Обычный режим.");
   return 1;
  }
  static void stopMic(){
   micSession++;
   guest=false;
   if(waiting!=null){waiting.cancel(false);waiting=null;}
   if(microphone!=null){
    microphone.stop();
    microphone=null;
    resetConversation();
    print("[Presence] Микрофон выключен.");
   }
  }
  static List<javax.sound.sampled.Mixer.Info> devices=List.of();
  static int listInputs(){
   devices=Microphone.devices();
   String device=prefs.getProperty("input","");
   print("[Presence] Вход: "+(device.isEmpty()?"по умолчанию":device));
   for(int i=0;i<devices.size();i++)print((i+1)+" • "+devices.get(i).getName());
   print("/presence mic use <номер> • 0 — по умолчанию");
   return 1;
  }
  static int selectInput(int number){
   if(devices.isEmpty())devices=Microphone.devices();
   if(number<0 || number>devices.size())return listInputs();
   String name=number==0?"":devices.get(number-1).getName();
   boolean restart=microphone!=null;
   stopMic();
   prefs.setProperty("input",name);
   save(prefs,cfg.resolve("settings.properties"));
   print("[Presence] Вход: "+(name.isEmpty()?"по умолчанию":name));
   return restart?mic(true):1;
  }
  static void meter(Minecraft mc){
   int value=microphone.level;
   int bars=Math.min(10,(int)(Math.log1p(value/40.)*2.7));
   String indicator="§c● §f"+microphone.status+" §a"+"▌".repeat(bars)+"§7"+"▌".repeat(10-bars);
   if(testing)indicator+=" §f"+value;
   mc.f_91065_.m_93063_(Component.m_237113_(indicator),false);
  }

  static int mic(boolean enabled){
   stopMic();
   if(!enabled)return 1;
   Minecraft mc=Minecraft.m_91087_();
   boolean remote=!Probe.configured();
   if(remote && (!shared || mc.m_91092_()!=null)){
    print("[Presence] На этом ПК нет подключения к Alienware.");
    return 0;
   }
   if(!active(mc) || !mc.m_91302_() || (won() && !testing)){
    print("[Presence] Войдите в мир и включите звук или чат.");
    return 0;
   }
   long session=micSession;
   guest=remote;
   if(guest)print("[Presence] Речь передаётся через хозяина мира. У него должен быть включён /presence relay on");
   microphone=new Microphone(guest,prefs.getProperty("input",""),(text,pcm)->mc.execute(()->{
    if(session==micSession && active(mc) && mc.m_91302_() && (mc.f_91080_==null || mc.f_91080_ instanceof net.minecraft.client.gui.screens.ChatScreen)){
     if(text.isBlank()){
      if(testing)print("[Presence] Есть звук, Whisper не разобрал слова.");
      return;
     }
     if(testing)print("[Presence] Речь распознана.");
     if(remembering && !testing && !Dialogue.intent(text).equals("quote"))recall.add(text,pcm);
     receive(text);
    }
   }),error->mc.execute(()->{
    if(session==micSession){stopMic();print("[Presence] "+error);}
   }));
   microphone.start();
   print("[Presence] Вход: "+prefs.getProperty("input","по умолчанию")+" • /presence mic list");
   return 1;
  }
  static boolean active(Minecraft mc){
   return world!=null && mc.f_91074_!=null && mc.f_91073_!=null && mc.f_91074_.m_6084_() && !mc.m_91104_() && !mode().equals("silent");
  }
  static void leave(){
   if(world==null)return;
   stopMic();
   stopVoice();
   Figure.clear();
   hosting=false;
   relaySession++;
   remembering=false;
   recall.clear();
   vault.clear();
   testing=false;
   clearPreview();
   resetConversation();
   remember();
   world=null;
   currentServer=null;
  }
  static void enter(Minecraft mc,Object server){
   currentServer=server;
   shared=mc.m_91403_()!=null && Shared.channel.isRemotePresent(mc.m_91403_().m_104910_());
   sharedSeals=0;
   ticks=0;
   String key;
   if(mc.m_91092_()!=null)key=mc.m_91092_().m_129843_(LevelResource.f_78182_).toAbsolutePath().normalize().toString();
   else key="remote:"+(mc.m_91089_()==null?"direct":mc.m_91089_().f_105363_)+":"+mc.f_91074_.m_20148_();
   world=cfg.resolve(UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".properties");
   mem=read(world);
   habits.clear();
   habit=mem.getProperty("habit","");
   for(String k:Dialogue.bank.keySet()){
    int value=number("habit."+k,0);
    if(value>0)habits.put(k,value);
   }
   mem.setProperty("sessions",Integer.toString(number("sessions",0)+1));
   mute=Math.min(2400,Math.max(0,number("delay",0)));
   elapsed=stationary=wounded=mining=0;
   encounter=0;
   nextScene=100+random.nextInt(150);
   moving=false;
   action="";
   lastY=mc.f_91074_.m_20186_();
   previousAction="";
   trigger="";
   reaction=0;
   idle=0;
   x=mc.f_91074_.m_20185_();
   z=mc.f_91074_.m_20189_();
   health=mc.f_91074_.m_21223_();
   resetConversation();
   if(Dialogue.valid(last)){
    history.addLast(Dialogue.line(last));
    older=number("older",-1);
   }
   remember();
   if(Files.isRegularFile(cfg.resolve("test-once.flag"))){
    try{Files.delete(cfg.resolve("test-once.flag"));test(true);}
    catch(java.io.IOException ignored){print("[Presence] /presence test on");}
   }
  }
  static void observe(Minecraft mc){
   var p=mc.f_91074_;
   double dx=p.m_20185_()-x,dz=p.m_20189_()-z;
   x=p.m_20185_();z=p.m_20189_();
   double dy=p.m_20186_()-lastY;
   lastY=p.m_20186_();
   boolean walked=dx*dx+dz*dz>.12;
   if(walked){moving=true;stationary=0;idle=0;}
   else if(++stationary>10)idle++;
   if(p.m_21223_()<health)wounded=12;
   health=p.m_21223_();
   boolean leap=dy>.3;
   if(wounded>0 && health<20)action="hurt";
   else if(mining>0)action="mine";
   else if(leap)action="jump";
   else if(p.m_20142_() && walked)action="run";
   else if(p.m_6144_())action="sneak";
   else if(idle>90)action="idle";
   else if(moving && stationary>=3 && stationary<12)action="stop";
   else if(p.m_20186_()<30)action="deep";
   else if(mc.f_91073_.m_46462_())action="night";
   else action="";
   if(wounded>0)wounded--;
   if(mining>0)mining--;
   Quests.check(action,p.m_20186_(),mc.f_91073_.m_46462_(),encounter>0,won());
   if(!action.isEmpty()){
    int count=habits.merge(action,1,Integer::sum);
    mem.setProperty("habit."+action,Integer.toString(count));
    if(count>habits.getOrDefault(habit,0)){
     habit=action;
     mem.setProperty("habit",habit);
    }
    // он реагирует на то, что игрок только что сделал — с задержкой в пару секунд
    if(!action.equals(previousAction) && reaction==0 && !testing && !won()){
     int chance=switch(action){
      case "hurt" -> 70;
      case "mine" -> 30;
      case "jump" -> 18;
      case "deep" -> 55;
      case "night" -> 40;
      case "idle" -> 35;
      case "run" -> 22;
      default -> 12;
     };
     if(random.nextInt(100)<chance && window==0 && mute==0){
      trigger=action;
      reaction=15+random.nextInt(45);
     }
    }
   }
   previousAction=action;
  }
  @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
   if(e.phase!=TickEvent.Phase.END)return;
   Minecraft mc=Minecraft.m_91087_();
   Object server=mc.m_91403_()!=null?mc.m_91403_():mc.m_91092_();
   if(mc.f_91074_==null || mc.f_91073_==null || server==null){leave();return;}
   if(server!=currentServer){leave();enter(mc,server);}
   if(testing && (mc.m_91092_()==null || mc.m_91092_().m_6992_()))test(false);
   if(shared && ticks%20==0)Shared.channel.sendToServer(new Shared.Status(!testing && !mode().equals("silent"),hosting && active(mc),guest && microphone!=null));
   if(microphone!=null && (!active(mc) || !mc.m_91302_() || (mc.f_91080_!=null && !(mc.f_91080_ instanceof net.minecraft.client.gui.screens.ChatScreen))))stopMic();
   if(!mc.m_91302_())stopVoice();
   if(!active(mc) || (won() && !testing)){
    if(mc.m_91104_())stopVoice();
    if(encounter>0){encounter=0;Figure.clear();}
    ticks++;
    return;
   }
   if(preview)updatePreview();
   if(!testing && mc.f_91080_==null && encounter>0)render(mc);
   if(mc.f_91072_!=null && mc.f_91072_.m_105296_())mining=5;
   if(microphone!=null && ticks%3==0)meter(mc);
   if(++ticks%20==0){
    
    observe(mc);
    elapsed++;
    if(quiet>0)quiet--;
    if(window>0 && --window==0){turns=0;history.clear();previousTopic="";}
    if(!testing){
     if(mute>0)mute--;
     if(reaction>0 && --reaction==0 && !trigger.isEmpty()){
      String topic=switch(trigger){
       case "jump" -> "run";
       case "idle" -> "quiet";
       default -> trigger;
      };
      if(window==0 && mute==0 && pending.isEmpty() && !busy.get() && mc.f_91080_==null)
       pending.add(new Turn("",topic,trigger,true));
      trigger="";
     }
     if(--nextScene<=0){
      nextScene=80+random.nextInt(180);
      if(window==0 && mute==0 && pending.isEmpty() && !busy.get() && mc.f_91080_==null){
       String scene=action;
       if(scene.isEmpty() && number("sessions",0)>1 && elapsed<400)scene="return";
       if(scene.isEmpty() && number("spoken",0)>0)scene="quiet";
       if(!scene.isEmpty() && random.nextInt(scene.equals(habit)?2:3)==0)pending.add(new Turn("",scene,action,true));
      }
     }
    }
    if(--sayTimer<=0){
     sayTimer=1700+random.nextInt(2600);
     if(!testing)modelSay(mc);
    }
    if(elapsed%60==0)remember();
   }
   if(quiet==0 && !pending.isEmpty() && mc.f_91080_==null && busy.compareAndSet(false,true))ask(pending.remove(),mc);
  }
  @SubscribeEvent public static void chat(ClientChatEvent e){
   if(active(Minecraft.m_91087_()) && (testing || !won()))receive(e.getMessage());
  }
  static void receive(String raw){
   String text=raw.strip();
   if(text.isEmpty() || text.startsWith("/"))return;
   String topic=Dialogue.intent(text);
   if(topic.equals("skip") || topic.equals("other")){
    if(testing)print("[Тест] Вне роли.");
    return;
   }
   if(remembering && !testing && !topic.equals("quote") && !topic.equals("other") && !topic.equals("skip")){
    if(!text.equals(recall.last()))recall.add(text,null);
    recall.save(mem);
   }
   if(testing && pending.size()>=24){
    print("[Presence] Очередь заполнена. Дождитесь ответа.");
    return;
   }
   if(!testing){
    if(window==0 && (mute>0 || topic.equals("other") || random.nextInt(100)>=(topic.equals("call")?9:4)))return;
    if(window>0 && random.nextInt(100)>=18)return;
    if(pending.size()>=2)return;
   }
   pending.add(new Turn(text.substring(0,Math.min(text.length(),240)),topic,action,false));
  }
  static void ask(Turn turn,Minecraft mc){
   String topic=Dialogue.follow(turn.topic,last,window>0);
   if(topic.equals("quote") && remembering && !testing){
    Memory.Clip clip=recall.lastSpoken();
    if(clip!=null){
     playback(clip);
     window=45;
     busy.set(false);
     return;
    }
    if(recall.last()!=null && !mode().equals("voice")){
     print("§8… §7"+recall.last());
     window=45;
     busy.set(false);
     return;
    }
   }
   if(turn.ambient && sharedSeals==2 && random.nextBoolean())topic="late";
   if(turn.ambient && sharedSeals==1 && random.nextInt(3)==0)topic="waiting";
   if(topic.equals("memory") && number("spoken",0)==0)topic="first";
   if(topic.equals("memory") && Dialogue.bank.containsKey("remember_"+habit))topic="remember_"+habit;
   if(topic.equals("hello") && number("spoken",0)>0)topic="helloAgain";
   if(window>0 && turn.topic.equals(previousTopic) && !List.of("other","clarify","hello").contains(turn.topic))topic="repeat";
   List<Integer> choices=Dialogue.options(topic,last,older);
   if(choices.isEmpty()){busy.set(false);return;}
   Map<String,Object> request=new HashMap<>();
   request.put("choices",choices);
   request.put("topic",topic);
   request.put("message",turn.text);
   request.put("history",List.copyOf(history));
   request.put("action",turn.action);
   request.put("habit",habit);
   request.put("visits",number("sessions",1));
   request.put("phase",testing?0:sharedSeals);
   request.put("nearby",mc.f_91073_.m_6907_().size()>1);
   request.put("disguise",encounter>0);
   if(remembering)request.put("memories",recall.context());
   String data=new com.google.gson.Gson().toJson(request);
   String encoded=Base64.getEncoder().encodeToString(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   long seq=generation;
   var player=mc.f_91074_;
   CompletableFuture.supplyAsync(()->Probe.configured()?Probe.request("story "+encoded):"").whenComplete((reply,error)->mc.execute(()->{
    busy.set(false);
    if(seq!=generation || player!=mc.f_91074_ || !active(mc) || (won() && !testing))return;
    if(turn.ambient && (!pending.isEmpty() || mc.f_91080_!=null || !action.equals(turn.action)))return;
    int id=Dialogue.pick(choices,error==null?reply:"");
    boolean remote=id>=0;
    if(!remote){
     if(!testing && ("presence/8 silent".equals(reply) || turn.topic.equals("other")))return;
     id=Dialogue.local(choices.subList(0,Math.min(3,choices.size())));
    }
    if(testing)print(remote?"§8[Тест • ноутбук]":"§8[Тест • локально]");
    deliver(turn,id);
   }));
  }
  static void echo(int id){
   if(!shared || !Dialogue.valid(id) || testing || won() || !active(Minecraft.m_91087_()) || id==last)return;
   generation++;
   pending.clear();
   show(id);
   older=last;last=id;
   previousTopic="";
   history.addLast(Dialogue.line(id));
   while(history.size()>3)history.removeFirst();
   window=40;
   quiet=4;
   mute=900+random.nextInt(1501);
   mem.setProperty("older",Integer.toString(older));
   mem.setProperty("last",Integer.toString(id));
   mem.setProperty("spoken",Integer.toString(number("spoken",0)+1));
   remember();
  }
  /**
   * Просит модель придумать фразу самой — не из готового списка.
   * Работает только если на ноутбуке обновлён мост (bridge9.py) и есть связь;
   * иначе молчит и остаются обычные пугалки.
   */
  static void modelSay(Minecraft mc){
   if(!active(mc) || !Probe.configured() || busy.get() || !pending.isEmpty() || mc.f_91080_!=null)return;
   if(won() || encounter>0)return;
   var clock=java.time.LocalTime.now();
   Map<String,Object> context=new HashMap<>();
   context.put("nick",mc.f_91074_.m_36316_().getName());
   context.put("action",action);
   context.put("habit",habit);
   context.put("visits",number("sessions",1));
   context.put("phase",sharedSeals);
   context.put("nearby",mc.f_91073_.m_6907_().size()>1);
   context.put("clock",String.format("%d:%02d",clock.getHour(),clock.getMinute()));
   context.put("depth",(int)Math.floor(mc.f_91074_.m_20186_()));
   context.put("night",mc.f_91073_.m_46462_());
   context.put("enemy",encounter>0);
   if(recall.last()!=null)context.put("last",recall.last());
   String data=new com.google.gson.Gson().toJson(context);
   String encoded=Base64.getEncoder().encodeToString(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   long seq=generation;
   CompletableFuture.supplyAsync(()->Probe.request("say "+encoded)).whenComplete((reply,error)->mc.execute(()->{
    if(seq!=generation || !active(mc))return;
    String text=invented(error==null?reply:"");
    if(text.isEmpty())return;
    if(shared)Shared.channel.sendToServer(new Shared.Craft(text));
    else say(new Shared.Say(mc.f_91074_.m_36316_().getName(),text,-1));
   }));
  }
  static String invented(String reply){
   if(reply==null || !reply.startsWith("presence/9 "))return "";
   String text=reply.substring(11).replaceAll("[\\r\\n]+"," ").replaceAll("[\\p{Cntrl}§]"," ")
    .replaceAll("[\"«»„“”]","").replaceAll("\\s+"," ").strip();
   if(text.length()<3)return "";
   if(text.length()>140)text=text.substring(0,140);
   if(text.matches("(?iu).*(presence/|http|assistant|system|user:|```).*"))return "";
   return text;
  }
  /** Сообщение в чат от чужого ника: обычная строка "<ник> текст". */
  static void say(Shared.Say msg){
   Minecraft mc=Minecraft.m_91087_();
   if(!active(mc) || mode().equals("silent"))return;
   String nick=msg.nick()==null || msg.nick().isBlank()?"?":msg.nick();
   print("§f<"+nick+"> §r"+msg.text());
   Quests.mark("strangers");
   if(msg.line()>=0 && !mode().equals("chat") && volume(mc)>0)speak(msg.line(),voice());
  }
  static void show(int id){
   String line=Dialogue.line(id);
   if(mode().equals("silent"))return;
   boolean audio=mode().equals("voice") || (mode().equals("mixed") && (testing || random.nextBoolean()));
   if(!audio || testing || volume(Minecraft.m_91087_())<=0)print("§8… §7"+line);
   if(audio && volume(Minecraft.m_91087_())>0)speak(id,voice());
  }
  static void deliver(Turn turn,int id){
   String line=Dialogue.line(id);
   show(id);
   if(shared && !testing)Shared.channel.sendToServer(new Shared.Echo(id));
   older=last;last=id;
   previousTopic=turn.topic;
   history.addLast(turn.text+" → "+line);
   while(history.size()>3)history.removeFirst();
   quiet=id<11?4:5;
   window=55;
   if(!testing){
    mem.setProperty("older",Integer.toString(older));
    mem.setProperty("last",Integer.toString(id));
    mem.setProperty("spoken",Integer.toString(number("spoken",0)+1));
    if(++turns>=2 || turn.topic.equals("leave")){
     window=0;turns=0;history.clear();pending.clear();
    }
    mute=900+random.nextInt(1501);
    remember();
   }
  }
 }
}


