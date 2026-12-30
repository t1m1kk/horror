package ru.presence.bridge;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import javax.sound.sampled.*;

final class Speech {
 static final AudioFormat FORMAT=new AudioFormat(16000,16,1,true,false);
 private static final String SCRIPT="""
  $ErrorActionPreference='Stop'
  Add-Type -AssemblyName System.Speech
  $s=[System.Speech.Synthesis.SpeechSynthesizer]::new()
  $voice=$s.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -eq 'ru-RU' } | Select-Object -First 1
  if(!$voice){exit 2}
  $s.SelectVoice($voice.VoiceInfo.Name)
  $s.Rate=-1
  $mem=[System.IO.MemoryStream]::new()
  $fmt=[System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(16000,[System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen,[System.Speech.AudioFormat.AudioChannel]::Mono)
  $s.SetOutputToAudioStream($mem,$fmt)
  $s.Speak([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Console]::ReadLine())))
  $s.SetOutputToNull()
  $mem.WriteTo([Console]::OpenStandardOutput())
  $s.Dispose()
  """;
 private static final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
  Thread t=new Thread(r,"Presence speech");
  t.setDaemon(true);
  return t;
 });
 private static final Map<Integer,byte[]> cache=new LinkedHashMap<>();
 private static volatile long session;
 private static volatile SourceDataLine output;
 private static volatile Process synth;
 static void stop(){
  session++;
  var line=output;
  if(line!=null)CompletableFuture.runAsync(line::close);
  var process=synth;
  if(process!=null)process.destroyForcibly();
 }
 static byte[] generate(String text) throws Exception {
  String powershell=System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
  String cmd=Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
  Process process=new ProcessBuilder(powershell,"-NoProfile","-NonInteractive","-EncodedCommand",cmd)
      .redirectError(ProcessBuilder.Redirect.DISCARD).start();
  synth=process;
  try{
   process.onExit().orTimeout(12,TimeUnit.SECONDS).exceptionally(e->{process.destroyForcibly();return null;});
   try(var stdin=process.getOutputStream()){
    stdin.write(Base64.getEncoder().encode(text.getBytes(StandardCharsets.UTF_8)));
    stdin.write(10);
   }
   byte[] pcm=process.getInputStream().readNBytes(640000);
   if(process.waitFor()!=0 || pcm.length<3200 || pcm.length>=640000)throw new IOException();
   return pcm;
  }finally{process.destroyForcibly();synth=null;}
 }
 static byte[] color(byte[] pcm,boolean whisper){
  double rate=whisper?.92:.76;
  int length=(int)(pcm.length/2/rate);
  byte[] result=new byte[(length+4800)*2];
  double prev=0;
  double[] delay=new double[3000];
  for(int i=0;i<length+4800;i++){
   int j=(int)(i*rate);
   double sample=j<pcm.length/2?(short)((pcm[2*j]&255)|(pcm[2*j+1]<<8)):0;
   double v=whisper?(sample-.74*prev)*.95:sample*.5;
   prev=sample;
   double echo=delay[i%delay.length];
   delay[i%delay.length]=v+echo*.28;
   int n=(int)(Math.tanh((v+echo*.22)/15000)*18000);
   result[2*i]=(byte)n;
   result[2*i+1]=(byte)(n>>8);
  }
  return result;
 }
 static void say(String text,boolean whisper,float gain,Runnable failed){
  long token=session;
  worker.execute(()->{
   if(token!=session)return;
   try{
    byte[] pcm=color(generate(text),whisper);
    if(token==session)play(-1,pcm,whisper,gain,failed);
   }catch(Exception e){if(token==session)failed.run();}
  });
 }
 static void play(int id,byte[] recording,boolean whisper,float gain,Runnable failed){
  long token=session;
  worker.execute(()->{
   if(token!=session || gain<=0)return;
   try{
    byte[] pcm=recording;
    if(pcm==null){
     if(!Dialogue.valid(id))return;
     int key=2*id+(whisper?1:0);
     pcm=cache.get(key);
     if(pcm==null){
      pcm=color(generate(Dialogue.line(id)),whisper);
      if(cache.size()>=24)cache.remove(cache.keySet().iterator().next());
      cache.put(key,pcm);
     }
    }
    if(token!=session)return;
    try(SourceDataLine line=AudioSystem.getSourceDataLine(FORMAT)){
     output=line;
     line.open(FORMAT,6400);
     if(token!=session)return;
     byte[] scaled=pcm.clone();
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
    }
   }catch(Exception e){if(token==session)failed.run();}
   finally{output=null;}
  });
 }
}
