package ru.presence.bridge;

import java.util.Random;

final class Hunt {
 static final int WAIT=0, APPEAR=1, MOVE=2, BURST=3, WON=4, END=5, WARN=6;
 static final byte STAND=0, WALK=1, RUN=2, STARE=3, REACH=4;
 static final byte NO_POSE=0, WALK_POSE=1, RUN_POSE=2, JUMP_POSE=3;
 static final byte NO_ACT=0, SWING=1, THROW=2, VANISH=3;

 final Random random;
 int delay, age, fuse, gaze, seals, escapes, pressure;
 double x,y,z;
 byte pose=NO_POSE, act=NO_ACT;
 int poseAge, actAge, hop, state=STAND, stateAge;
 boolean wantsPoint, thrown;
 double wx,wz;

 Hunt(Random random,int seals,int escapes){
  this.random=random;
  this.seals=Math.max(0,Math.min(3,seals));
  this.escapes=Math.max(0,Math.min(100,escapes));
  delay=20*(100+random.nextInt(90));
 }
 boolean ready(){return seals<3 && age==0 && --delay<=0;}
 void start(double x,double y,double z){
  this.x=x;this.y=y;this.z=z;
  age=1;
  gaze=0;
  fuse=0;
  pressure=0;
  pose=NO_POSE;
  act=NO_ACT;
  poseAge=actAge=hop=stateAge=0;
  state=STAND;
  wantsPoint=true;
  thrown=false;
 }
 int step(boolean watching,double dx,double dz){
  return step(watching,dx,dz,false);
 }
 int step(boolean watching,double dx,double dz,boolean disguised){
  if(age==0)return WAIT;
  age++;
  gaze=watching?gaze+1:Math.max(0,gaze-2);
  if(gaze>=50){
   seals++;
   finish();
   return WON;
  }
  double distance=Math.hypot(dx,dz);
  if(distance>17 || age>300){
   escapes=Math.min(100,escapes+1);
   finish();
   return END;
  }
  if(fuse>0 && --fuse==0){
   if(distance>6)escapes=Math.min(100,escapes+1);
   finish();
   return BURST;
  }
  if((!watching || disguised) && distance>1.8 && fuse==0){
   double speed=disguised?.048:.022+Math.min(.03,escapes*.003+seals*.006);
   x+=dx/distance*speed;
   z+=dz/distance*speed;
  }
  if(distance<3 && !watching)pressure++;
  else pressure=Math.max(0,pressure-1);
  if(fuse==0 && (pressure>=40 || (age==60 && seals>0 && random.nextInt(6)==0))){
   fuse=90;
   return WARN;
  }
  return age%4==0?MOVE:WAIT;
 }
 /**
  * Наблюдатель: не идёт следом за игроком и не копирует его движения.
  * Пока на него смотрят — стоит неподвижно. Отвернулся — смещается в сторону,
  * подходит ближе мелкими шагами и оказывается там, где его не ждут (blink
  * делает сервер через APPEAR). Прыжков нет вообще.
  */
 int stepHuman(boolean watching,double dx,double dz){
  if(age==0)return WAIT;
  age++;
  double distance=Math.hypot(dx,dz);
  if(distance>20 || age>420){
   escapes=Math.min(100,escapes+1);
   finish();
   act=VANISH;
   return END;
  }
  if(act==VANISH)return WAIT;
  if(actAge>0 && --actAge==0){
   byte done=act;
   act=NO_ACT;
   if(done==THROW || done==VANISH){
    finish();
    act=VANISH;
    return END;
   }
  }
  gaze=watching?gaze+1:Math.max(0,gaze-2);
  if(gaze>=55){
   finish();
   act=VANISH;
   return END;
  }
  if(watching && act==NO_ACT){
   pose=STARE;
   poseAge++;
   wantsPoint=false;
   hop=0;
   return age%4==0?MOVE:WAIT;
  }
  if(act==NO_ACT && stateAge--<=0){
   pickState(distance);
   stateAge=70+random.nextInt(90);
  }
  boolean moved=false;
  if(act==NO_ACT && wantsPoint && distance>4.2){
   double tx=wx-x,tz=wz-z;
   double target=Math.hypot(tx,tz);
   if(target<1.2){
    wantsPoint=false;
   }else{
    double speed=Math.min(state==RUN?.115:.055,target);
    x+=tx/target*speed;
    z+=tz/target*speed;
    moved=true;
   }
  }
  if(act==NO_ACT && !moved && !wantsPoint && state!=STARE && distance>4.2 && distance<11){
   double speed=.028;
   x+=dx/distance*speed;
   z+=dz/distance*speed;
   moved=true;
  }
  if(act==NO_ACT && distance<3.4 && random.nextInt(140)==0){
   act=SWING;
   actAge=12;
   pose=NO_POSE;
  } else if(act==NO_ACT && age>160 && distance<10 && random.nextInt(220)==0){
   act=THROW;
   actAge=16;
   pose=NO_POSE;
  }
  if(act==NO_ACT)pose=moved?(state==RUN?RUN_POSE:WALK_POSE):NO_POSE;
  hop=0;
  poseAge++;
  return age%4==0?MOVE:WAIT;
 }
 private void pickState(double distance){
  int roll=random.nextInt(100);
  if(distance>9 || roll<40){
   state=WALK;
   wantsPoint=true;
  } else if(roll<58){
   state=RUN;
   wantsPoint=true;
  } else if(roll<88){
   state=STAND;
   wantsPoint=false;
  } else {
   state=STARE;
   wantsPoint=false;
  }
 }
 void finish(){
  age=0;
  fuse=0;
  hop=0;
  pose=NO_POSE;
  act=NO_ACT;
  actAge=0;
  poseAge=0;
  stateAge=0;
  wantsPoint=false;
  thrown=false;
  delay=20*(95+random.nextInt(120));
 }
}
