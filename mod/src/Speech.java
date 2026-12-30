package ru.presence.bridge;

import java.util.concurrent.*;
import javax.sound.sampled.*;

/**
 * Воспроизведение уже записанной речи (свои фразы игрока, голос двойника).
 * Никакого синтеза во время игры: все реплики персонажа берутся из assets
 * (голоса a/b), поэтому голос всегда один и тот же.
 */
final class Speech {
 static final AudioFormat FORMAT=new AudioFormat(16000,16,1,true,false);
 private static final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
  Thread t=new Thread(r,"Presence speech");
  t.setDaemon(true);
  return t;
 });
 private static volatile long session;
 private static volatile SourceDataLine output;
 static void stop(){
  session++;
  var line=output;
  if(line!=null)CompletableFuture.runAsync(line::close);
 }
 static void play(byte[] recording,float gain,Runnable failed){
  if(recording==null || recording.length<3200 || gain<=0)return;
  long token=session;
  worker.execute(()->{
   if(token!=session)return;
   try(SourceDataLine line=AudioSystem.getSourceDataLine(FORMAT)){
    output=line;
    line.open(FORMAT,6400);
    if(token!=session)return;
    byte[] scaled=recording.clone();
    for(int i=1;i<scaled.length;i+=2){
     int sample=(scaled[i]<<8)|(scaled[i-1]&255);
     int value=(int)(sample*gain);
     scaled[i-1]=(byte)value;
     scaled[i]=(byte)(value>>8);
    }
    line.start();
    for(int offset=0;offset<scaled.length && token==session;offset+=1280)
     line.write(scaled,offset,Math.min(1280,scaled.length-offset));
    if(token==session)line.drain();
   }catch(Exception e){if(token==session)failed.run();}
   finally{output=null;}
  });
 }
}
