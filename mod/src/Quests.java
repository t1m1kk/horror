package ru.presence.bridge;

import java.util.List;
import net.minecraft.client.Minecraft;

/** Сюжет: этапы, которые открываются по мере того, как игрок узнаёт существо. */
final class Quests {
 record Stage(String id,String title,String hint){}

 static final List<Stage> stages=List.of(
  new Stage("answer","Кто-то отвечает","Поговори с ним — в чате или в микрофон. Хотя бы раз."),
  new Stage("see","Оно стоит рядом","Дождись появления фигуры. Не подходи."),
  new Stage("gaze","Не оборачивайся","Смотри на неё, пока она не исчезнет."),
  new Stage("voice","Твой голос","Включи память и услышь свою фразу её голосом."),
  new Stage("deep","Под землёй","Спустись ниже −40. Оно последует."),
  new Stage("night","Ночью","Встреться с ним после заката."),
  new Stage("strangers","Чужими руками","Получи сообщение от чужого ника."),
  new Stage("seals","Три печати","Пройди историю до конца: три встречи."));

 static Stage byId(String id){
  for(Stage stage:stages)if(stage.id().equals(id))return stage;
  return null;
 }

 static boolean done(String id){
  return Presence.Client.mem!=null && "1".equals(Presence.Client.mem.getProperty("quest."+id));
 }

 static int completed(){
  int count=0;
  for(Stage stage:stages)if(done(stage.id()))count++;
  return count;
 }

 static String next(){
  for(Stage stage:stages)if(!done(stage.id()))return stage.hint();
  return "История пройдена. Оно всё ещё ждёт.";
 }

 /** Отмечает этап выполненным и пишет об этом в чат. Без повторов. */
 static void mark(String id){
  if(id==null || Presence.Client.mem==null || Presence.Client.world==null)return;
  if(done(id))return;
  Stage stage=byId(id);
  if(stage==null)return;
  Presence.Client.mem.setProperty("quest."+id,"1");
  Presence.Client.remember();
  Presence.Client.print("§8[Квест] §f"+stage.title()+" §8— выполнено");
  String hint=next();
  if(!hint.isEmpty())Presence.Client.print("§8[Квест] §7дальше: "+hint);
 }

 static void check(String action,double y,boolean night,boolean encounter,boolean won){
  if(y<-40)mark("deep");
  if(night && encounter)mark("night");
  if(won)mark("seals");
  if("deep".equals(action))mark("deep");
 }

 static void reset(){
  if(Presence.Client.mem==null)return;
  for(Stage stage:stages)Presence.Client.mem.remove("quest."+stage.id());
  Presence.Client.remember();
 }

 static String title(String id){
  Stage stage=byId(id);
  return stage==null?id:stage.title();
 }

 static Minecraft mc(){return Minecraft.m_91087_();}
}
