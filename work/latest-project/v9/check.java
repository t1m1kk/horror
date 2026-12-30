package ru.presence.bridge;
import java.util.*;
class Verify {
 public static void main(String[] args) throws Exception {
  for(String s:List.of("Сколько времени","Как скрафтить стол","Что делать с железом","Как найти алмазы","Какая погода","Подскажи рецепт","Как дела","Реши задачу","Где купить хлеб","Как приготовить суп","Как пройти игру","Сколько будет два плюс два")){
   String t=Dialogue.intent(s);
   assert t.equals("skip")||t.equals("other"):t;
  }
  int count=0;
  for(int id=0;id<148;id++)if(Dialogue.valid(id)){
   assert Dialogue.line(id).equals(java.nio.file.Files.readAllLines(java.nio.file.Path.of("work/v9/lines.txt")).get(id));
   count++;
  }
  for(var group:Dialogue.bank.values())for(int id:group)assert Dialogue.valid(id):id;
  assert count==85;
  byte[] data=Speech.generate("Слышишь? Я здесь.");
  assert data.length>5000;
  System.out.println("Speech PCM "+data.length);
  for(boolean whisper:new boolean[]{false,true}){
   byte[] output=Speech.color(data,whisper);
   int high=0;
   for(int i=1;i<output.length;i+=2)high=Math.max(high,Math.abs(output[i]));
   assert high>4;
  }
  Hunt h=new Hunt(new Random(5),0,0);
  h.start(0,0,0);
  for(int i=0;i<49;i++)h.step(true,2,0);
  assert h.step(true,2,0)==Hunt.WON;
  assert h.seals==1;
  h.start(0,0,0);
  int result=0;
  for(int i=0;i<140;i++){result=h.step(false,2,0);if(result==Hunt.BURST)break;}
  assert result==Hunt.BURST;
  System.out.println("PASS "+count);
 }
}
