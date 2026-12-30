package ru.presence.bridge;
import java.util.*;

final class Memory {
 private final Deque<String> phrases=new ArrayDeque<>();
 private final Deque<Clip> clips=new ArrayDeque<>();
 record Clip(String text,byte[] pcm){}
 void load(Properties settings){
  clear();
  for(int i=0;i<12;i++){
   String text=settings.getProperty("phrase."+i,"");
   if(!text.isBlank() && text.length()<=96)phrases.addLast(text);
  }
 }
 void clear(){phrases.clear();clips.clear();}
 void clearAudio(){clips.clear();}
 void save(Properties settings){
  for(int i=0;i<12;i++)settings.remove("phrase."+i);
  int i=0;
  for(String text:phrases)settings.setProperty("phrase."+i++,text);
 }
 List<String> context(){
  List<String> result=new ArrayList<>(phrases);
  return result.subList(Math.max(0,result.size()-3),result.size());
 }
 void add(String raw,byte[] pcm){
  String text=raw.strip().replaceAll("[\\p{Cntrl}§]","").replaceAll("\\s+"," ");
  if(text.length()<3 || text.length()>96 || text.startsWith("/") || Dialogue.intent(text).equals("skip"))return;
  if(text.matches("(?iu).*(парол|секрет|токен|адрес|телефон|https?|@|\\d{3}).*"))return;
  phrases.remove(text);
  phrases.addLast(text);
  if(phrases.size()>12)phrases.removeFirst();
  if(pcm!=null && pcm.length>=6400 && pcm.length<=192000){
   clips.removeIf(c->c.text.equals(text));
   clips.addLast(new Clip(text,pcm.clone()));
   if(clips.size()>6)clips.removeFirst();
  }
 }
 Clip take(){
  return clips.pollFirst();
 }
 Clip lastSpoken(){return clips.peekLast();}
 String last(){return phrases.peekLast();}
}
