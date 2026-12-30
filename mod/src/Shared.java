package ru.presence.bridge;

import java.nio.file.*;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod.EventBusSubscriber(modid="presence_bridge")
public final class Shared {
 static final SimpleChannel channel=NetworkRegistry.newSimpleChannel(
  new ResourceLocation("presence_bridge","scene"),()->"12",
  Shared::compatible,Shared::compatible);
 static boolean compatible(String version){
  return NetworkRegistry.acceptMissingOr("12"::equals).test(version);
 }
 record Status(boolean playing,boolean host,boolean guest){}
 record Echo(int line){}
 record Spoken(int line){}
 /** Сообщение в чат от чужого ника: выглядит как обычная строка "<ник> текст". */
 record Say(String nick,String text,int line){
  static void str(FriendlyByteBuf buf,String value){
   byte[] bytes=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
   buf.writeShort(bytes.length);
   buf.writeBytes(bytes);
  }
  static String str(FriendlyByteBuf buf){
   byte[] bytes=new byte[buf.readUnsignedShort()];
   buf.readBytes(bytes);
   return new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
  }
  static void encode(Say message,FriendlyByteBuf buf){
   str(buf,message.nick);
   str(buf,message.text);
   buf.writeShort(message.line);
  }
  static Say decode(FriendlyByteBuf buf){
   String nick=str(buf),text=str(buf);
   return new Say(nick,text,buf.readShort());
  }
 }
 /** Текст, который придумала модель на ПК игрока: приходит на сервер и уходит всем. */
 record Craft(String text){
  static void encode(Craft message,FriendlyByteBuf buf){Say.str(buf,message.text);}
  static Craft decode(FriendlyByteBuf buf){return new Craft(Say.str(buf));}
 }
 record Scene(int event,int seals,double x,double y,double z,float yaw,UUID mask,byte pose,byte action){
  static void encode(Scene message,FriendlyByteBuf buf){
   buf.writeByte(message.event);
   buf.writeByte(message.seals);
   buf.writeDouble(message.x);
   buf.writeDouble(message.y);
   buf.writeDouble(message.z);
   buf.writeFloat(message.yaw);
   buf.writeByte(message.pose);
   buf.writeByte(message.action);
   buf.writeBoolean(message.mask!=null);
   if(message.mask!=null){buf.writeLong(message.mask.getMostSignificantBits());buf.writeLong(message.mask.getLeastSignificantBits());}
  }
  static Scene decode(FriendlyByteBuf buf){
   int event=buf.readUnsignedByte(),seals=buf.readUnsignedByte();
   double x=buf.readDouble(),y=buf.readDouble(),z=buf.readDouble();
   float yaw=buf.readFloat();
   byte pose=(byte)buf.readUnsignedByte(),action=(byte)buf.readUnsignedByte();
   return new Scene(event,seals,x,y,z,yaw,buf.readBoolean()?new UUID(buf.readLong(),buf.readLong()):null,pose,action);
  }
 }
 static void register(){
  Relay.register();
  channel.messageBuilder(Echo.class,2,NetworkDirection.PLAY_TO_SERVER)
   .encoder((msg,buf)->buf.writeByte(msg.line())).decoder(buf->new Echo(buf.readUnsignedByte()))
   .consumerMainThread((msg,context)->{
    ServerPlayer player=context.get().getSender();
    if(player!=null){
     Shared game=games.get(player.m_284548_().m_7654_());
     if(game!=null)game.echo(player,msg.line());
    }
   }).add();
  channel.messageBuilder(Spoken.class,3,NetworkDirection.PLAY_TO_CLIENT)
   .encoder((msg,buf)->buf.writeByte(msg.line())).decoder(buf->new Spoken(buf.readUnsignedByte()))
   .consumerMainThread((msg,context)->Presence.Client.echo(msg.line())).add();
  channel.messageBuilder(Status.class,1,NetworkDirection.PLAY_TO_SERVER)
   .encoder((msg,buf)->buf.writeBoolean(msg.playing()).writeBoolean(msg.host()).writeBoolean(msg.guest())).decoder(buf->new Status(buf.readBoolean(),buf.readBoolean(),buf.readBoolean()))
   .consumerMainThread((msg,context)->{
    ServerPlayer player=context.get().getSender();
    if(player!=null){
     Shared game=games.get(player.m_284548_().m_7654_());
     if(game!=null)game.status.put(player,new Participation(game.ticks,msg.playing(),msg.host(),msg.guest()));
    }
   }).add();
  channel.messageBuilder(Scene.class,0,NetworkDirection.PLAY_TO_CLIENT)
   .encoder(Scene::encode).decoder(Scene::decode)
   .consumerMainThread((msg,context)->Presence.Client.scene(msg)).add();
  channel.messageBuilder(Say.class,10,NetworkDirection.PLAY_TO_CLIENT)
   .encoder(Say::encode).decoder(Say::decode)
   .consumerMainThread((msg,context)->Presence.Client.say(msg)).add();
  channel.messageBuilder(Craft.class,11,NetworkDirection.PLAY_TO_SERVER)
   .encoder(Craft::encode).decoder(Craft::decode)
   .consumerMainThread((msg,context)->{
    ServerPlayer player=context.get().getSender();
    if(player!=null){
     Shared game=games.get(player.m_284548_().m_7654_());
     if(game!=null)game.craft(player,msg.text());
    }
   }).add();
 }
 static final Map<MinecraftServer,Shared> games=new IdentityHashMap<>();
 record Participation(int tick,boolean playing,boolean host,boolean guest){}
 final Relay relay=new Relay(this);
 final Map<ServerPlayer,Participation> status=new IdentityHashMap<>();
 final Path file;
 final Hunt hunt;
 int dangerDelay;
 net.minecraft.world.entity.item.PrimedTnt explosive;
 void threat(ServerPlayer player){
  if(dangerDelay>0 || explosive!=null || hunt.random.nextInt(7)!=0)return;
  var level=player.m_284548_();
  if(!level.m_46469_().m_46207_(net.minecraft.world.level.GameRules.f_46132_))return;
  double angle=Math.toRadians(player.m_146908_());
  double x=player.m_20185_()+Math.sin(angle)*2.1,z=player.m_20189_()-Math.cos(angle)*2.1;
  double y=player.m_20186_();
  var pos=net.minecraft.core.BlockPos.m_274561_(x,y+.15,z);
  if(!level.m_8055_(pos).m_60795_() || !level.m_8055_(pos.m_7494_()).m_60795_() || level.m_8055_(pos.m_7495_()).m_60795_())return;
  var charge=new net.minecraft.world.entity.item.PrimedTnt(level,x,y,z,null);
  charge.m_32085_(100);
  if(level.m_7967_(charge)){
   explosive=charge;
   dangerDelay=20*60*25;
   level.m_5594_(null,pos,net.minecraft.sounds.SoundEvents.f_12512_,net.minecraft.sounds.SoundSource.HOSTILE,1f,1f);
  }
 }
 @SubscribeEvent public static void detonate(net.minecraftforge.event.level.ExplosionEvent.Detonate event){
  var explosion=event.getExplosion();
  if(!(explosion.m_253049_() instanceof net.minecraft.world.entity.item.PrimedTnt tnt))return;
  for(Shared game:games.values()){
   if(game.explosive!=tnt)continue;
   var blocks=event.getAffectedBlocks();
   var level=event.getLevel();
   blocks.removeIf(pos->{
    var state=level.m_8055_(pos);
    return !state.m_60713_(net.minecraft.world.level.block.Blocks.f_50069_) && !state.m_60713_(net.minecraft.world.level.block.Blocks.f_50493_) && !state.m_60713_(net.minecraft.world.level.block.Blocks.f_50652_);
   });
   if(blocks.size()>3)blocks.subList(3,blocks.size()).clear();
   event.getAffectedEntities().removeIf(e->!(e instanceof ServerPlayer p) || !game.playing(p));
   game.explosive=null;
   return;
  }
 }
 void cancelCharge(){
  if(explosive!=null){explosive.m_146870_();explosive=null;}
 }


 ServerPlayer target;
 UUID mask;
 float yaw;
 int ticks;
 int lastEcho=-100;
 final Map<ServerPlayer,Watch> watch=new IdentityHashMap<>();
 final Deque<String> said=new ArrayDeque<>();
 int fearDelay=200;
 int craftUsed=-1000;
 int peekTimer=120,peekPhase;
 double homeX,homeZ;
 static final class Watch{
  int visits,deaths,ticks,still;
  boolean dead;
  double lastX,lastY,lastZ;
 }
 void echo(ServerPlayer sender,int id){
  if(!playing(sender) || hunt.seals>=3 || ticks-lastEcho<60 || !Dialogue.valid(id))return;
  lastEcho=ticks;
  for(ServerPlayer receiver:status.keySet()){
   if(receiver==sender || !playing(receiver) || receiver.m_9236_()!=sender.m_9236_())continue;
   double dx=receiver.m_20185_()-sender.m_20185_();
   double dy=receiver.m_20186_()-sender.m_20186_();
   double dz=receiver.m_20189_()-sender.m_20189_();
   if(dx*dx+dy*dy+dz*dz<=256)channel.send(PacketDistributor.PLAYER.with(()->receiver),new Spoken(id));
  }
 }
 boolean playing(ServerPlayer player){
  Participation entry=status.get(player);
  return entry!=null && entry.playing && ticks-entry.tick<=100 && eligible(player);
 }
 boolean connected(ServerPlayer player){
  Participation entry=status.get(player);
  return entry!=null && ticks-entry.tick<=100 && eligible(player);
 }
 Shared(MinecraftServer server){
  Path folder=server.m_129843_(LevelResource.f_78182_).toAbsolutePath().normalize();
  file=folder.resolve("presence-progress.properties");
  Properties state=load(file);
  if(!Files.exists(file)){
   String id=UUID.nameUUIDFromBytes(folder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
   state=load(Path.of("config","presence-bridge",id+".properties"));
  }
  dangerDelay=Math.max(0,number(state,"dangerDelay"));
  hunt=new Hunt(new Random(),number(state,"seals"),number(state,"escapes"));
 }
 static Properties load(Path path){
  Properties state=new Properties();
  if(Files.isRegularFile(path))try(var input=Files.newInputStream(path)){state.load(input);}
  catch(java.io.IOException|IllegalArgumentException ex){state.clear();}
  return state;
 }
 static int number(Properties state,String name){
  try{return Integer.parseInt(state.getProperty(name,"0"));}
  catch(NumberFormatException ex){return 0;}
 }
 void save(){
  Properties state=new Properties();
  state.setProperty("dangerDelay",String.valueOf(dangerDelay));
  state.setProperty("seals",String.valueOf(hunt.seals));
  state.setProperty("escapes",String.valueOf(hunt.escapes));
  try{
   Path tmp=Files.createTempFile(file.getParent(),"presence",".tmp");
   try(var output=Files.newOutputStream(tmp)){state.store(output,"The Presence");}
   Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
  }catch(java.io.IOException ex){System.err.println("[Presence] Cannot save world progress");}
 }
 @SubscribeEvent public static void stop(ServerStoppedEvent event){
  Shared game=games.remove(event.getServer());
  if(game!=null){game.cancelCharge();game.save();}
 }
 @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event){
  if(event.phase!=TickEvent.Phase.END)return;
  var server=event.getServer();
  var players=server.m_6846_().m_11314_();
  if(players.isEmpty()){Shared game=games.get(server);if(game!=null)game.cancelCharge();return;}
  games.computeIfAbsent(server,Shared::new).update(players);
 }
 static void send(ServerPlayer player,Scene message){
  channel.send(PacketDistributor.PLAYER.with(()->player),message);
 }
 static void send(ServerPlayer player,Say message){
  channel.send(PacketDistributor.PLAYER.with(()->player),message);
 }
 static boolean eligible(ServerPlayer p){
  return p.m_6084_() && !p.m_5833_() && !p.m_5803_();
 }
 void update(List<ServerPlayer> players){
  ticks++;
  if(dangerDelay>0)dangerDelay--;
  if(explosive!=null && (!playing(target) || explosive.m_213877_()))cancelCharge();
  List<ServerPlayer> active=new ArrayList<>();
  status.keySet().retainAll(players);
  watch.keySet().retainAll(players);
  relay.expire();
  for(ServerPlayer p:players){
   Watch w=watch.computeIfAbsent(p,k->new Watch());
   if(w.ticks==0){
    w.visits++;
    w.lastX=p.m_20185_();
    w.lastZ=p.m_20189_();
   }
   w.ticks++;
   if(Math.hypot(p.m_20185_()-w.lastX,p.m_20189_()-w.lastZ)<.03)w.still++;
   else w.still=0;
   w.lastX=p.m_20185_();
   w.lastY=p.m_20186_();
   w.lastZ=p.m_20189_();
   if(p.m_21223_()<=0){
    if(!w.dead){w.deaths++;w.dead=true;}
   } else w.dead=false;
   Participation entry=status.get(p);
   if(entry==null || ticks-entry.tick>100)continue;
   if(ticks==entry.tick+1)send(p,new Scene(Hunt.WAIT,hunt.seals,0,0,0,0,null,Hunt.NO_POSE,Hunt.NO_ACT));
   if(entry.playing && eligible(p))active.add(p);
  }
  if(!active.isEmpty())fear(active);
  if(hunt.age==0){
   if(explosive!=null)return;
   if(!active.isEmpty() && hunt.ready()){
    target=active.get(hunt.random.nextInt(active.size()));
    if(!appear(target))hunt.delay=200;
    else {
     mask=null;
     if(hunt.random.nextInt(100)<(hunt.seals==0?35:65)){
      List<ServerPlayer> candidates=new ArrayList<>(active);
      candidates.remove(target);
      mask=(candidates.isEmpty()?target:candidates.get(hunt.random.nextInt(candidates.size()))).m_20148_();
     }
     broadcast(active,Hunt.APPEAR);
     extinguish(target);
     if(hunt.random.nextInt(100)<60)curse(active);
    }
   }
   return;
  }
  if(!active.contains(target)){
   cancelCharge();
   hunt.finish();
   broadcast(active,Hunt.END);
   return;
  }
  if(Math.abs(target.m_20186_()-hunt.y)>6){
   cancelCharge();
   hunt.finish();
   broadcast(active,Hunt.END);
   return;
  }
  Vec3 point=new Vec3(hunt.x,hunt.y+1.6,hunt.z);
  boolean watching=false;
  for(ServerPlayer p:active){
   if(p.m_9236_()!=target.m_9236_())continue;
   Vec3 eye=p.m_146892_();
   Vec3 offset=point.m_82546_(eye);
   if(Math.abs(p.m_20186_()-hunt.y)>5 || Math.hypot(p.m_20185_()-hunt.x,p.m_20189_()-hunt.z)>14)continue;
   if(p.m_20154_().m_82526_(offset.m_82541_())>.975 && visible(p,eye,point)){
    watching=true;
    break;
   }
  }
  if(mask!=null && (hunt.gaze>40 || hunt.age>240))mask=null;
  if(mask==null && !watching && hunt.act==Hunt.NO_ACT && hunt.age>60 && hunt.random.nextInt(80)==0)blink(target,active);
  if(hunt.act==Hunt.NO_ACT){
   if(peekPhase==0 && --peekTimer<=0){
    homeX=hunt.x;
    homeZ=hunt.z;
    double px=target.m_20185_()-hunt.x,pz=target.m_20189_()-hunt.z;
    double pd=Math.hypot(px,pz);
    if(pd>2.4){
     hunt.x+=px/pd*1.15;
     hunt.z+=pz/pd*1.15;
    }
    peekPhase=1;
    peekTimer=22;
   } else if(peekPhase==1 && --peekTimer<=0){
    hunt.x=homeX;
    hunt.z=homeZ;
    peekPhase=0;
    peekTimer=90+hunt.random.nextInt(140);
   }
  }
  double dx=target.m_20185_()-hunt.x,dz=target.m_20189_()-hunt.z;
  int result;
  if(mask==null){
   result=hunt.step(watching,dx,dz);
  }else{
   if(hunt.wantsPoint)pickPoint(target);
   result=hunt.stepHuman(watching,dx,dz);
   if(hunt.act==Hunt.THROW && !hunt.thrown){
    hunt.thrown=true;
    throwItem(target);
   }
  }
  if(result==Hunt.WARN)threat(target);
  if(result==Hunt.WON || result==Hunt.END)cancelCharge();
  if(result==Hunt.BURST && explosive==null){
   for(ServerPlayer p:active){
    if(p.m_9236_()!=target.m_9236_())continue;
    double distance=Math.hypot(p.m_20185_()-hunt.x,p.m_20189_()-hunt.z);
    if(distance<4.5 && Math.abs(p.m_20186_()-hunt.y)<3 && visible(p,p.m_146892_(),point))
     p.m_6469_(p.m_9236_().m_269111_().m_269425_(),(float)(12-2*distance));
   }
  }
  if(result==Hunt.WON || result==Hunt.BURST || result==Hunt.END)save();
  if(result!=Hunt.WAIT)broadcast(active,result);
 }
 /** Гасит факелы рядом с местом, где он появился. */
 void extinguish(ServerPlayer player){
  var level=player.m_284548_();
  int cx=(int)Math.floor(hunt.x),cy=(int)Math.floor(hunt.y)+1,cz=(int)Math.floor(hunt.z);
  int count=0;
  for(int dx=-8;dx<=8;dx++)for(int dy=-3;dy<=3;dy++)for(int dz=-8;dz<=8;dz++){
   var pos=new net.minecraft.core.BlockPos(cx+dx,cy+dy,cz+dz);
   var state=level.m_8055_(pos);
   if(state.m_60713_(net.minecraft.world.level.block.Blocks.f_50081_)
    || state.m_60713_(net.minecraft.world.level.block.Blocks.f_50082_)){
    level.m_7471_(pos,false);
    if(++count>=4)return;
   }
  }
 }
 /** Темнота в глазах у тех, кто рядом: редко — слепота, чаще — сумрак. */
 void curse(List<ServerPlayer> players){
  for(ServerPlayer p:players){
   if(Math.hypot(p.m_20185_()-hunt.x,p.m_20189_()-hunt.z)>14)continue;
   boolean blind=hunt.random.nextInt(100)<25;
   var effect=blind?net.minecraft.world.effect.MobEffects.f_19610_:net.minecraft.world.effect.MobEffects.f_216964_;
   p.m_7292_(new net.minecraft.world.effect.MobEffectInstance(effect,blind?60:160,0));
  }
 }
 /** Текст от модели, придуманный на ПК игрока: проверяем и отдаём всем в измерении. */
 void craft(ServerPlayer sender,String raw){
  if(ticks-craftUsed<40)return;
  if(raw==null)return;
  String text=raw.replaceAll("[\\p{Cntrl}§]"," ").replaceAll("\\s+"," ").strip();
  if(text.length()<3 || text.length()>140)return;
  if(!playing(sender))return;
  craftUsed=ticks;
  List<ServerPlayer> same=new ArrayList<>();
  List<String> nicks=new ArrayList<>();
  for(ServerPlayer p:status.keySet()){
   if(p.m_9236_()!=sender.m_9236_() || !playing(p))continue;
   same.add(p);
   nicks.add(p.m_36316_().getName());
  }
  if(same.isEmpty())return;
  String own=sender.m_36316_().getName();
  String other=null;
  for(String n:nicks)if(!n.equals(own)){other=n;break;}
  String nick=other!=null && hunt.random.nextInt(100)<40?other:own;
  Say message=new Say(nick,text,-1);
  for(ServerPlayer p:same)send(p,message);
 }
 /** Точка за укрытием: оттуда игрок её не видит — угол дома, ствол дерева, склон. */
 boolean hiddenSpot(ServerPlayer player){
  var level=player.m_284548_();
  for(int i=0;i<16;i++){
   double angle=Math.toRadians(hunt.random.nextInt(360));
   double radius=5+hunt.random.nextDouble()*9;
   double x=player.m_20185_()-Math.sin(angle)*radius,z=player.m_20189_()+Math.cos(angle)*radius;
   var pos=net.minecraft.core.BlockPos.m_274561_(x,player.m_20186()+.2,z);
   if(!level.m_8055_(pos).m_60795_() || !level.m_8055_(pos.m_7494_()).m_60795_())continue;
   if(visible(player,player.m_146892_(),new Vec3(x,player.m_20186()+1.5,z)))continue;
   hunt.x=x;
   hunt.y=player.m_20186_();
   hunt.z=z;
   return true;
  }
  return false;
 }
 /**
  * Страх в чате: сообщение приходит всем игрокам измерения и выглядит
  * как обычная строка чата от чужого (или своего) ника.
  */
 void fear(List<ServerPlayer> active){
  if(--fearDelay>0)return;
  ServerPlayer target=active.get(hunt.random.nextInt(active.size()));
  Watch stat=watch.get(target);
  if(stat==null)return;
  fearDelay=260+hunt.random.nextInt(560);
  if(stat.ticks<200 || hunt.random.nextInt(100)<30)return;
  List<ServerPlayer> same=new ArrayList<>();
  List<String> nicks=new ArrayList<>();
  for(ServerPlayer p:active){
   if(p.m_9236_()!=target.m_9236_())continue;
   same.add(p);
   nicks.add(p.m_36316_().getName());
  }
  if(same.isEmpty())return;
  String own=target.m_36316_().getName();
  String other=null;
  for(String n:nicks)if(!n.equals(own)){other=n;break;}
  boolean night=target.m_9236_().m_46462_();
  java.time.LocalTime clock=java.time.LocalTime.now();
  Fear.Fact fact=new Fear.Fact(own,other,stat.visits,stat.deaths,Math.max(1,stat.ticks/1200),
   clock.getHour(),clock.getMinute(),(int)Math.ceil(target.m_21223_()),(int)Math.floor(target.m_20186_()),
   night,nicks.size());
  String text=null;
  int line=-1;
  if(hunt.random.nextInt(100)<45){
   String topic=night?"night":fact.depth()<40?"deep":fact.hp()<=10?"hurt":"call";
   List<Integer> ids=Dialogue.bank.get(topic);
   if(ids!=null && !ids.isEmpty()){
    line=ids.get(hunt.random.nextInt(ids.size()));
    text=Dialogue.line(line);
   }
  }
  if(text==null){
   for(int i=0;i<4 && (text==null || said.contains(text));i++)text=Fear.text(fact,hunt.random);
   if(text==null || said.contains(text))return;
  }
  if(hunt.random.nextInt(100)<35)curse(same);
  said.addLast(text);
  while(said.size()>10)said.removeFirst();
  Say message=new Say(Fear.nick(fact,hunt.random),text,line);
  for(ServerPlayer p:same)send(p,message);
 }
 boolean pickPoint(ServerPlayer player){
  var level=player.m_284548_();
  for(int i=0;i<12;i++){
   double angle=Math.toRadians(player.m_146908_()+70+hunt.random.nextInt(220));
   double radius=6+hunt.random.nextDouble()*7;
   double x=player.m_20185_()-Math.sin(angle)*radius,z=player.m_20189_()+Math.cos(angle)*radius;
   var pos=net.minecraft.core.BlockPos.m_274561_(x,player.m_20186_()+.2,z);
   if(!level.m_8055_(pos).m_60795_() || !level.m_8055_(pos.m_7494_()).m_60795_())continue;
   hunt.wx=x;
   hunt.wz=z;
   return true;
  }
  hunt.wantsPoint=false;
  return false;
 }
 /** Мгновенно переносит фигуру в новую точку, пока на неё не смотрят. */
 boolean blink(ServerPlayer player,List<ServerPlayer> active){
  if(hunt.random.nextInt(100)<70 && hiddenSpot(player)){
   hunt.wantsPoint=false;
   hunt.pose=Hunt.NO_POSE;
   broadcast(active,Hunt.APPEAR);
   return true;
  }
  if(!pickPoint(player))return false;
  hunt.x=hunt.wx;
  hunt.y=player.m_20186_();
  hunt.z=hunt.wz;
  hunt.wantsPoint=false;
  hunt.pose=Hunt.NO_POSE;
  broadcast(active,Hunt.APPEAR);
  return true;
 }
 void throwItem(ServerPlayer player){
  var level=player.m_284548_();
  var choices=new net.minecraft.world.item.Item[]{
   net.minecraft.world.item.Items.f_42594_,
   net.minecraft.world.item.Items.f_42500_,
   net.minecraft.world.item.Items.f_42000_,
   net.minecraft.world.item.Items.f_42406_,
   net.minecraft.world.item.Items.f_42583_,
   net.minecraft.world.item.Items.f_42413_,
   net.minecraft.world.item.Items.f_42587_,
   net.minecraft.world.item.Items.f_42749_,
   net.minecraft.world.item.Items.f_42484_,
   net.minecraft.world.item.Items.f_42412_};
  var stack=new net.minecraft.world.item.ItemStack(choices[hunt.random.nextInt(choices.length)]);
  double dx=player.m_20185_()-hunt.x,dz=player.m_20189_()-hunt.z;
  double distance=Math.max(.001,Math.hypot(dx,dz));
  var item=new net.minecraft.world.entity.item.ItemEntity(level,hunt.x,hunt.y+1.35,hunt.z,stack,
   dx/distance*.32,.17,dz/distance*.32);
  item.m_32010_(30);
  if(!level.m_7967_(item))return;
  level.m_5594_(null,net.minecraft.core.BlockPos.m_274561_(hunt.x,hunt.y+1,hunt.z),
   net.minecraft.sounds.SoundEvents.f_12520_,net.minecraft.sounds.SoundSource.HOSTILE,.7f,.9f);
 }
 static boolean visible(ServerPlayer player,Vec3 eye,Vec3 point){
  return player.m_9236_().m_45547_(new ClipContext(eye,point,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player)).m_6662_()==HitResult.Type.MISS;
 }
 boolean appear(ServerPlayer p){
  if(hunt.random.nextBoolean() && hiddenSpot(p)){
   hunt.start(hunt.x,hunt.y,hunt.z);
   return true;
  }
  double y=p.m_20186_();
  for(int i=0;i<12;i++){
   double angle=Math.toRadians(p.m_146908_()+65+hunt.random.nextInt(230));
   double radius=3+hunt.random.nextDouble()*4;
   double x=p.m_20185_()-Math.sin(angle)*radius,z=p.m_20189_()+Math.cos(angle)*radius;
   if(!visible(p,p.m_146892_(),new Vec3(x,y+1.6,z)))continue;
   if(!p.m_9236_().m_8055_(net.minecraft.core.BlockPos.m_274561_(x,y+.2,z)).m_60795_())continue;
   hunt.start(x,y,z);
   return true;
  }
  return false;
 }
 void broadcast(List<ServerPlayer> active,int event){
  yaw=(float)Math.toDegrees(Math.atan2(hunt.x-target.m_20185_(),target.m_20189_()-hunt.z));
  Scene message=new Scene(event,hunt.seals,hunt.x,hunt.y,hunt.z,yaw,mask,hunt.pose,hunt.act);
  for(ServerPlayer p:active){
   if(event==Hunt.WON || (p.m_9236_()==target.m_9236_() && Math.hypot(p.m_20185_()-hunt.x,p.m_20189_()-hunt.z)<24))send(p,message);
  }
 }
}
