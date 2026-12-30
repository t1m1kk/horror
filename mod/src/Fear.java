package ru.presence.bridge;

import java.util.*;

/**
 * Тексты, которые сущность выдаёт в чат от чужого ника.
 * Никаких «шёпотов» и пометок: сообщение выглядит как обычная строка чата
 * "<ник> текст", будто её написал игрок.
 */
final class Fear {
 record Fact(String nick,String other,int visits,int deaths,int minutes,int hour,int minute,
             int hp,int depth,boolean night,int players){}

 private static final String[] NIGHT={
  "не спится?",
  "сейчас %clock%. почему ты ещё здесь",
  "ночью тут никого не должно быть",
  "я тоже не сплю",
  "выйди на минуту. я подожду",
  "%nick%, уже %clock%",
  "в это время здесь всегда тихо",
  "ты слышишь, как гудит компьютер?"
 };

 private static final String[] EVENING={
  "солнце уходит",
  "скоро стемнеет. останься",
  "не выходи на улицу после заката",
  "%nick%, ты закрыл дверь?"
 };

 private static final String[] VISITS={
  "ты приходишь сюда %visits% раз",
  "в прошлый раз ты ушёл раньше",
  "%visits%. я считал каждое появление",
  "ты снова тут. я знал",
  "я ждал тебя дольше, чем ты думаешь"
 };

 private static final String[] DEATHS={
  "%deaths% смертей. я все запомнил",
  "в этот раз постарайся дольше",
  "ты умирал %deaths% раз в этих местах",
  "мне нравится, как ты возвращаешься",
  "каждый раз ты приходишь заново"
 };

 private static final String[] DEEP={
  "на %depth% блоках вниз темнее",
  "не копай вниз",
  "%nick%, под тобой пустота",
  "я слышу эхо, когда ты копаешь",
  "здесь внизу я и жил"
 };

 private static final String[] HURT={
  "у тебя %hp% сердец. хватит",
  "%nick%, ты истекаешь",
  "перевяжись, я подожду",
  "больно? я помню это"
 };

 private static final String[] IDLE={
  "ты стоишь уже %minutes% минут",
  "ты не двигаешься. мне это нравится",
  "%nick%, ты там?",
  "я тоже стою",
  "чего ты ждёшь"
 };

 private static final String[] OTHERS={
  "%other%, ты его видишь?",
  "%other%, подойди к нему",
  "почему %nick% молчит",
  "%other% уже у двери",
  "%other% и %nick%. вас двое. я вижу обоих",
  "%nick%, он стоит у тебя за спиной",
  "спроси %other%, слышит ли он это",
  "%other%, не отходи от него"
 };

 private static final String[] SELF={
  "я не один в комнате",
  "кто это в шкафу",
  "не оборачивайся",
  "я закрыл дверь",
  "ты только что писал не это",
  "я не помню, как это написал",
  "здесь холодно даже в игре",
  "у меня руки в земле",
  "я стою у тебя за спиной",
  "включи свет в комнате",
  "я вижу твоё отражение в мониторе",
  "ты давно не моргал"
 };

 private static final String[] GLITCH={
  "стоп",
  "я не писал это",
  "удали это сообщение",
  "я тебя вижу",
  "тише",
  "%nick%",
  "не читай дальше",
  "оно рядом",
  "повтори за мной",
  "я помню твой голос"
 };

 private static final String[] SESSION={
  "ты играешь уже %minutes% минут",
  "%minutes% минут. выйди, поешь",
  "%nick%, у тебя %hp% сердец и %minutes% минут в игре",
  "сколько можно"
 };

 private static String fill(String template,Fact f){
  String other=f.other()==null?f.nick():f.other();
  return template
   .replace("%nick%",f.nick())
   .replace("%other%",other)
   .replace("%visits%",Integer.toString(Math.max(1,f.visits())))
   .replace("%deaths%",Integer.toString(f.deaths()))
   .replace("%minutes%",Integer.toString(Math.max(1,f.minutes())))
   .replace("%clock%",String.format("%d:%02d",f.hour(),f.minute()))
   .replace("%hp%",Integer.toString(f.hp()))
   .replace("%depth%",Integer.toString(f.depth()));
 }

 /** Подбирает одну строку под то, что сейчас происходит с игроком. */
 static String text(Fact f,Random random){
  List<String> pool=new ArrayList<>();
  if(f.night())pool.addAll(Arrays.asList(NIGHT));
  else pool.addAll(Arrays.asList(EVENING));
  if(f.visits()>1)pool.addAll(Arrays.asList(VISITS));
  if(f.deaths()>0)pool.addAll(Arrays.asList(DEATHS));
  if(f.depth()<40)pool.addAll(Arrays.asList(DEEP));
  if(f.hp()<=10)pool.addAll(Arrays.asList(HURT));
  if(f.minutes()>=25)pool.addAll(Arrays.asList(SESSION));
  if(f.players()>1)pool.addAll(Arrays.asList(OTHERS));
  pool.addAll(Arrays.asList(SELF));
  pool.addAll(Arrays.asList(GLITCH));
  if(f.minutes()<5)pool.removeIf(line->line.contains("%minutes%"));
  if(f.players()<2)pool.removeIf(line->line.contains("%other%"));
  String line=pool.get(random.nextInt(pool.size()));
  return fill(line,f);
 }

 /** Ник, от которого уйдёт сообщение: иногда копирует чужой. */
 static String nick(Fact f,Random random){
  if(f.other()!=null && random.nextInt(100)<45)return f.other();
  return f.nick();
 }
}
