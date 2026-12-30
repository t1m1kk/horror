package ru.presence.bridge;

import java.util.Random;

final class Hunt {
 static final int WAIT=0, APPEAR=1, MOVE=2, BURST=3, WON=4, END=5, WARN=6;
 final Random random;
 int delay, age, fuse, gaze, seals, escapes, pressure;
 double x,y,z;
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
 void finish(){
  age=0;
  fuse=0;
  delay=20*(95+random.nextInt(120));
 }
}
