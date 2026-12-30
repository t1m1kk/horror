package ru.presence.bridge;

import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;

final class Relay {
 record Upload(long token,byte[] sound){}
 record Request(long token,java.util.UUID guest,byte[] sound){}
 record Answer(long token,String text){}
 record Reply(long token,String text){}
 record Voice(byte[] data){}
 record Playback(byte[] data){}
 record Waiting(ServerPlayer guest,ServerPlayer host,long token,int tick){}
 final Map<ServerPlayer,Waiting> pending=new IdentityHashMap<>();
 private final Shared game;
 private int next;
 Relay(Shared game){this.game=game;}
 static void encode(FriendlyByteBuf b,long token,byte[] audio){
  b.writeLong(token);
  b.writeShort(audio.length);
  b.writeBytes(audio);
 }
 static byte[] read(FriendlyByteBuf b){
  int size=b.readUnsignedShort();
  if(size<800 || size>24000 || b.readableBytes()!=size)throw new IllegalArgumentException();
  byte[] audio=new byte[size];
  b.readBytes(audio);
  return audio;
 }
 static void register(){
  var ch=Shared.channel;
  ch.messageBuilder(Voice.class,8,NetworkDirection.PLAY_TO_SERVER)
   .encoder((m,b)->encode(b,0,m.data)).decoder(b->{b.readLong();return new Voice(read(b));})
   .consumerMainThread((msg,c)->{
    var sender=c.get().getSender();
    Shared game=owner(sender);
    if(game!=null)game.relay.mimic(sender,msg.data);
   }).add();
  ch.messageBuilder(Playback.class,9,NetworkDirection.PLAY_TO_CLIENT)
   .encoder((m,b)->encode(b,0,m.data)).decoder(b->{b.readLong();return new Playback(read(b));})
   .consumerMainThread((msg,c)->Presence.Client.hearCopy(msg.data)).add();
  ch.messageBuilder(Upload.class,4,NetworkDirection.PLAY_TO_SERVER)
   .encoder((m,b)->encode(b,m.token,m.sound)).decoder(b->new Upload(b.readLong(),read(b)))
   .consumerMainThread((msg,c)->{
    var user=c.get().getSender();
    Shared game=owner(user);
    if(game!=null)game.relay.offer(user,msg);
   }).add();
  ch.messageBuilder(Request.class,5,NetworkDirection.PLAY_TO_CLIENT)
   .encoder((m,b)->{
    b.writeLong(m.token);
    b.writeLong(m.guest.getMostSignificantBits());
    b.writeLong(m.guest.getLeastSignificantBits());
    encode(b,0,m.sound);
   })
   .decoder(b->{
    long token=b.readLong();
    java.util.UUID guest=new java.util.UUID(b.readLong(),b.readLong());
    b.readLong();
    return new Request(token,guest,read(b));
   })
   .consumerMainThread((msg,c)->Presence.Client.relay(msg)).add();
  ch.messageBuilder(Answer.class,6,NetworkDirection.PLAY_TO_SERVER)
   .encoder((m,b)->{b.writeLong(m.token);b.m_130070_(m.text);}).decoder(b->new Answer(b.readLong(),b.m_130136_(240)))
   .consumerMainThread((msg,c)->{
    var user=c.get().getSender();
    Shared game=owner(user);
    if(game!=null)game.relay.answer(user,msg);
   }).add();
  ch.messageBuilder(Reply.class,7,NetworkDirection.PLAY_TO_CLIENT)
   .encoder((m,b)->{b.writeLong(m.token);b.m_130070_(m.text);}).decoder(b->new Reply(b.readLong(),b.m_130136_(240)))
   .consumerMainThread((msg,c)->Presence.Client.relayReply(msg)).add();
 }
 static Shared owner(ServerPlayer player){
  return player==null?null:Shared.games.get(player.m_284548_().m_7654_());
 }
 int lastCopy=-100;
 void mimic(ServerPlayer sender,byte[] sound){
  if(game.hunt.age==0 || game.hunt.age>60 || game.ticks-lastCopy<100 || !game.playing(sender) || game.mask==null)return;
  Shared.Participation entry=game.status.get(sender);
  boolean owner=game.mask.equals(sender.m_20148_());
  boolean host=entry!=null && entry.host();
  if(!owner && !host)return;
  lastCopy=game.ticks;
  for(ServerPlayer receiver:game.status.keySet()){
   if(receiver==sender || !game.playing(receiver) || receiver.m_9236_()!=game.target.m_9236_())continue;
   if(Math.hypot(receiver.m_20185_()-game.hunt.x,receiver.m_20189_()-game.hunt.z)>18)continue;
   Shared.channel.send(PacketDistributor.PLAYER.with(()->receiver),new Playback(sound));
  }
 }
 void offer(ServerPlayer guest,Upload msg){
  if(game.ticks<next || !game.connected(guest) || !game.status.get(guest).guest() || pending.containsKey(guest))return;
  for(ServerPlayer host:game.status.keySet()){
   if(host==guest || !game.connected(host) || !game.status.get(host).host() || !host.m_284548_().m_7654_().m_7779_(host.m_36316_()))continue;
   next=game.ticks+20;
   long id=game.hunt.random.nextLong();
   pending.put(guest,new Waiting(guest,host,msg.token,game.ticks));
   ids.put(id,guest);
   Shared.channel.send(PacketDistributor.PLAYER.with(()->host),new Request(id,guest.m_20148_(),msg.sound));
   return;
  }
 }
 final Map<Long,ServerPlayer> ids=new HashMap<>();
 void answer(ServerPlayer host,Answer msg){
  ServerPlayer guest=ids.get(msg.token);
  Waiting wait=pending.get(guest);
  if(wait==null || wait.host!=host || !game.connected(host) || !game.connected(guest) || !game.status.get(guest).guest() || !game.status.get(host).host())return;
  pending.remove(guest);
  ids.remove(msg.token);
  Shared.channel.send(PacketDistributor.PLAYER.with(()->guest),new Reply(wait.token,msg.text));
 }
 void expire(){
  pending.values().removeIf(w->game.ticks-w.tick>300 || !game.connected(w.guest) || !game.connected(w.host));
  ids.values().removeIf(p->!pending.containsKey(p));
 }
 static byte[] compact(byte[] pcm){
  byte[] result=new byte[pcm.length/4];
  for(int i=0;i<result.length;i++)result[i]=pcm[4*i+1];
  return result;
 }
 static byte[] restore(byte[] audio){
  byte[] result=new byte[audio.length*4];
  for(int i=0;i<audio.length;i++)result[4*i+1]=result[4*i+3]=audio[i];
  return result;
 }
 static String recognize(byte[] audio){
  String result=Probe.request("audio "+Base64.getEncoder().encodeToString(audio));
  if(result.equals("presence/6 mute"))return "";
  if(result.startsWith("presence/6 speech ")){
   String text=new String(Base64.getDecoder().decode(result.substring(18)),java.nio.charset.StandardCharsets.UTF_8);
   return text.substring(0,Math.min(text.length(),240));
  }
  throw new IllegalStateException();
 }
}
