package ru.presence.bridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Меню мода: сюжет (квесты) и настройки. Открывается Caps Lock или /presence menu. */
final class Panel extends Screen {
 private final int page;

 Panel(int page){
  super(Component.m_237113_("The Presence"));
  this.page=page;
 }

 Panel(){this(0);}

 static void open(int page){
  Minecraft mc=Minecraft.m_91087_();
  if(mc!=null)mc.m_91152_(new Panel(page));
 }

 static void open(){
  open(0);
 }

 private void button(int x,int y,int w,int h,String label,Runnable action){
  m_142416_(Button.m_253074_(Component.m_237113_(label),pressed->action.run()).m_252987_(x,y,w,h).m_253136_());
 }

 @Override protected void m_7856_(){
  int cx=this.f_96543_/2;
  button(cx-160,26,100,20,"Сюжет",()->open(0));
  button(cx-52,26,104,20,"Настройки",()->open(1));
  button(cx+60,26,100,20,"Закрыть",this::m_7379_);
  if(page==0){
   button(cx-60,this.f_96544_-30,120,20,"Сбросить сюжет",()->{
    Quests.reset();
    Presence.Client.print("§8[Квест] §7сюжет сброшен");
    open(0);
   });
   return;
  }
  int left=cx-160,right=cx+4,top=64,step=24,w=156,h=20;
  button(left,top,w,h,(Presence.Client.microphone!=null?"Микрофон: вкл":"Микрофон: выкл"),()->{
   Presence.Client.mic(Presence.Client.microphone==null);
   open(1);
  });
  button(left,top+step,w,h,"Выбрать микрофон",()->{
   Presence.Client.listInputs();
   open(1);
  });
  button(left,top+step*2,w,h,"Режим: "+mode(),()->{
   String next=switch(Presence.Client.mode()){
    case "mixed" -> "voice";
    case "voice" -> "chat";
    case "chat" -> "silent";
    default -> "mixed";
   };
   Presence.Client.option("mode",next);
   open(1);
  });
  button(left,top+step*3,w,h,"Голос: "+Presence.Client.voice().toUpperCase(java.util.Locale.ROOT),()->{
   Presence.Client.option("voice",Presence.Client.voice().equals("a")?"b":"a");
   open(1);
  });
  button(right,top,w,h,(Presence.Client.remembering?"Память: вкл":"Память: выкл"),()->{
   Presence.Client.memory(!Presence.Client.remembering);
   open(1);
  });
  button(right,top+step,w,h,"Стереть фразы",()->{
   Presence.Client.clearMemory();
   open(1);
  });
  button(right,top+step*2,w,h,(Presence.Client.testing?"Тест: вкл":"Тест: выкл"),()->{
   Presence.Client.test(!Presence.Client.testing);
   open(1);
  });
  button(right,top+step*3,w,h,"Проверить связь",()->{
   Presence.Client.check();
   open(1);
  });
 }

 private static String mode(){
  return switch(Presence.Client.mode()){
   case "voice" -> "голос";
   case "chat" -> "чат";
   case "silent" -> "тишина";
   default -> "смешанный";
  };
 }

 /** Мир не встаёт на паузу: в меню нельзя спрятаться от того, что идёт снаружи. */
 @Override public boolean m_7043_(){return false;}

 @Override public void m_88315_(GuiGraphics gui,int mouseX,int mouseY,float partial){
  super.m_88315_(gui,mouseX,mouseY,partial);
  var font=Minecraft.m_91087_().f_91062_;
  int cx=this.f_96543_/2;
  gui.m_280653_(font,Component.m_237113_("§8The Presence"),cx-160,10,0xFFFFFF);
  if(page==0){
   gui.m_280653_(font,Component.m_237113_("§fСюжет §8("+Quests.completed()+"/"+Quests.stages.size()+")"),cx-160,52,0xFFFFFF);
   int y=70;
   for(Quests.Stage stage:Quests.stages){
    boolean done=Quests.done(stage.id());
    gui.m_280653_(font,Component.m_237113_((done?"§a✔ §7":"§8• §8")+stage.title()),cx-160,y,0xFFFFFF);
    y+=18;
   }
   gui.m_280653_(font,Component.m_237113_("§8дальше: §7"+Quests.next()),cx-160,y+8,0xFFFFFF);
   gui.m_280653_(font,Component.m_237113_("§8Caps Lock — это меню. Стрелки/мышь — кнопки, Esc — закрыть."),cx-160,this.f_96544_-46,0xFFFFFF);
   return;
  }
  gui.m_280653_(font,Component.m_237113_("§fНастройки"),cx-160,52,0xFFFFFF);
  gui.m_280653_(font,Component.m_237113_("§8Речь и микрофон настраиваются здесь. Права на прослушивание не выдаются — микрофон включает только сам игрок."),cx-160,this.f_96544_-52,0xFFFFFF);
  gui.m_280653_(font,Component.m_237113_("§8Вход: §7"+(Presence.Client.prefs.getProperty("input","по умолчанию"))),cx-160,this.f_96544_-38,0xFFFFFF);
 }
}
