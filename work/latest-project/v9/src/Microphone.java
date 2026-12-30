package ru.presence.bridge;
import javax.sound.sampled.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

final class Microphone {
 private static final AudioFormat FORMAT=new AudioFormat(16000,16,1,true,false);
 private static final DataLine.Info NEED=new DataLine.Info(TargetDataLine.class,FORMAT);
 private volatile boolean running=true;
 private volatile TargetDataLine input;
 private final java.util.function.BiConsumer<String,byte[]> result;
 private final Consumer<String> failure;
 private final String device;
 private final boolean guest;
 private final java.util.concurrent.atomic.AtomicBoolean sending=new java.util.concurrent.atomic.AtomicBoolean();
 volatile long quietUntil;
 volatile int level;
 volatile String status="Подключение";
 volatile boolean ready;
 static List<Mixer.Info> devices(){
  List<Mixer.Info> list=new ArrayList<>();
  for(Mixer.Info info:AudioSystem.getMixerInfo()){
   if(AudioSystem.getMixer(info).isLineSupported(NEED))list.add(info);
  }
  return list;
 }
 Microphone(boolean guest,String device,java.util.function.BiConsumer<String,byte[]> result,Consumer<String> failure){
  this.guest=guest;
  this.device=device;
  this.result=result;
  this.failure=failure;
 }
 private TargetDataLine open() throws LineUnavailableException {
  if(device.isEmpty())return AudioSystem.getTargetDataLine(FORMAT);
  for(Mixer.Info info:devices()){
   if(info.getName().equals(device))return (TargetDataLine)AudioSystem.getMixer(info).getLine(NEED);
  }
  throw new LineUnavailableException();
 }
 void start(){
  Thread worker=new Thread(this::capture,"Presence voice");
  worker.setDaemon(true);
  worker.start();
 }
 void stop(){
  running=false;
  TargetDataLine current=input;
  if(current!=null)CompletableFuture.runAsync(current::close);
 }
 private void capture(){
  try(TargetDataLine line=open()){
   input=line;
   if(!running)return;
   line.open(FORMAT,6400);
   if(!running)return;
   line.start();
   ready=true;
   status="Слушаю";
   byte[] frame=new byte[1280];
   ByteArrayOutputStream clip=new ByteArrayOutputStream();
   int voiced=0,silence=0;
   double floor=35;
   while(running){
    int count=line.read(frame,0,frame.length);
    if(!running)return;
    if(count<=0)throw new LineUnavailableException();
    long energy=0;
    for(int i=1;i<count;i+=2){
     int sample=(frame[i]<<8)|(frame[i-1]&255);
     energy+=sample*sample;
    }
    int rms=(int)Math.sqrt(energy/(count/2.0));
    level=Math.max(rms,level*8/10);
    if(System.nanoTime()<quietUntil){
     clip.reset(); voiced=0; silence=0;
     status="Пауза на время озвучки";
     continue;
    }
    int threshold=(int)Math.max(65,Math.min(600,floor*2.7));
    if(rms>threshold){voiced++;silence=0;}
    else {
     silence++;
     if(voiced==0)floor=.96*floor+.04*rms;
    }
    if(voiced>0)clip.write(frame,0,count);
    if(!sending.get())status=voiced>0?"Слышу звук":"Слушаю";
    if(silence>=11 || clip.size()>=(guest?94000:190000)){
     if(voiced>=4 && clip.size()>=6400 && sending.compareAndSet(false,true)){
      byte[] data=clip.toByteArray();
      status="Распознаю";
      CompletableFuture.runAsync(()->send(data)).whenComplete((v,e)->sending.set(false));
     }
     clip.reset(); voiced=0; silence=0;
    }
   }
  }catch(Exception e){if(running)failure.accept("Не удалось открыть вход. Проверьте /presence mic list");}
 }
 private void send(byte[] data){
  if(!running)return;
  if(guest){
   try{
    String text=Presence.Client.guestSpeech(data);
    if(running)result.accept(text,data);
   }catch(Exception e){if(running)failure.accept("Проверьте /presence relay on у хозяина мира.");}
   return;
  }
  String reply=Probe.request("audio "+Base64.getEncoder().encodeToString(data));
  if(!running)return;
  if(reply.equals("presence/6 mute")){
   result.accept("",null);
   return;
  }
  if(reply.startsWith("presence/6 speech ")){
   try{
    String phrase=new String(Base64.getDecoder().decode(reply.substring(18)),StandardCharsets.UTF_8);
    if(running)result.accept(phrase,data);
    return;
   }catch(IllegalArgumentException ignored){}
  }
  failure.accept("Распознавание недоступно. Проверьте Whisper и мост 8.");
 }
}


