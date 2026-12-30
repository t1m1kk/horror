package ru.presence.bridge;

import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

@Mod.EventBusSubscriber(modid="presence_bridge",value=Dist.CLIENT)
public final class Figure {
 private static final ResourceLocation TEXTURE=new ResourceLocation("presence_bridge","textures/entity/keeper.png");
 private static ModelPart root;
 private static DoublePlayer mask;
 private static UUID copied;
 private static double x,y,z,prevX,prevY,prevZ;
 private static float facing;
 private static int age,timeout;
 private static boolean moving;
 private static byte posture,act;
 private static int actAge;
 private static float hop;
 private static final class DoublePlayer extends RemotePlayer {
  final AbstractClientPlayer original;
  DoublePlayer(Minecraft mc,AbstractClientPlayer original){
   super(mc.f_91073_,original.m_36316_());
   this.original=original;
   m_20234_(-1905738);
   for(EquipmentSlot slot:EquipmentSlot.values())m_8061_(slot,original.m_6844_(slot).m_41777_());
  }
  @Override public ResourceLocation m_108560_(){return original.m_108560_();}
  @Override public String m_108564_(){return original.m_108564_();}
  @Override public boolean m_36170_(PlayerModelPart part){return original.m_36170_(part);}
 }
 static void clear(){timeout=0;age=0;mask=null;copied=null;posture=Hunt.NO_POSE;act=Hunt.NO_ACT;actAge=0;hop=0;}
 static void update(Shared.Scene scene){
  var mc=Minecraft.m_91087_();
  if(mc.f_91073_==null || mc.f_91074_==null)return;
  boolean start=timeout==0 || scene.event()==Hunt.APPEAR;
  if(start || !java.util.Objects.equals(copied,scene.mask())){
   mask=null;
   copied=scene.mask();
   if(copied!=null && mc.f_91073_.m_46003_(copied) instanceof AbstractClientPlayer other)mask=new DoublePlayer(mc,other);
  }
  prevX=start?scene.x():x;prevY=start?scene.y():y;prevZ=start?scene.z():z;
  x=scene.x();y=scene.y();z=scene.z();
  facing=scene.yaw();
  moving=Math.hypot(x-prevX,z-prevZ)>.015;
  posture=scene.pose();
  if(scene.action()!=act){
   act=scene.action();
   actAge=act==Hunt.SWING?12:act==Hunt.THROW?16:0;
  }
  if(start)hop=0;
  timeout=12;
 }
 static void tick(){
  if(timeout<=0)return;
  if(--timeout==0){clear();return;}
  age++;
  if(actAge>0)actAge--;
  else if(act!=Hunt.NO_ACT)act=Hunt.NO_ACT;
  float target=posture==Hunt.JUMP_POSE?.55f:0f;
  hop+=(target-hop)*.3f;
  if(mask!=null){
   mask.f_267362_.m_267566_(moving?.36f:0,.35f);
   mask.f_19797_=age;
  }
 }
 @SubscribeEvent public static void name(RenderNameTagEvent event){
  if(mask!=null && event.getEntity()==mask){
   event.setContent(mask.original.m_5446_());
   event.setResult(Event.Result.ALLOW);
  }
 }
 private static void box(PartDefinition parent,String name,int u,int v,float px,float py,float pz,
                          float bx,float by,float bz,int width,int height,int depth){
  parent.m_171599_(name,CubeListBuilder.m_171558_().m_171514_(u,v).m_171481_(bx,by,bz,width,height,depth),
                    PartPose.m_171419_(px,py,pz));
 }
 private static ModelPart create(){
  MeshDefinition mesh=new MeshDefinition();
  PartDefinition base=mesh.m_171576_();
  box(base,"head",0,0,0,7,0,-4.5f,-11,-4,9,11,8);
  box(base,"collar",84,0,0,7,0,-6,-2,-3.5f,12,4,7);
  box(base,"coat",40,0,0,8,0,-4.5f,0,-3,9,17,6);
  box(base,"left",0,28,5,8,0,-1.5f,0,-2,3,18,4);
  box(base,"right",30,28,-5,8,0,-1.5f,0,-2,3,18,4);
  box(base,"leftHand",72,60,5,25,0,-1,0,-1,2,8,2);
  box(base,"rightHand",96,60,-5,25,0,-1,0,-1,2,8,2);
  box(base,"leftLeg",0,60,2.4f,24,0,-1.5f,0,-2,3,16,4);
  box(base,"rightLeg",35,60,-2.4f,24,0,-1.5f,0,-2,3,16,4);
  box(base,"tail",0,96,0,22,2,-5,0,-1,10,11,2);
  box(base,"key",60,96,0,12,-3,-1,0,-1,2,6,1);
  box(base,"hook",60,106,0,16,-3,-2,0,-1,4,1,1);
  return LayerDefinition.m_171565_(mesh,128,128).m_171564_();
 }
 static void draw(PoseStack pose,MultiBufferSource buffers,int light,float t){
  if(root==null)root=create();
  boolean run=posture==Hunt.RUN_POSE;
  float stride=moving?(float)Math.sin(t*(run?.62f:.38f)):0;
  float sway=(float)Math.sin(t*.09f);
  float swing=0;
  if(actAge>0 && (act==Hunt.SWING || act==Hunt.THROW)){
   float progress=1f-actAge/(float)(act==Hunt.SWING?12:16);
   swing=(float)Math.sin(progress*Math.PI)*(act==Hunt.SWING?1.6f:2.2f);
  }
  float lean=posture==Hunt.JUMP_POSE?.35f:run?.22f:0f;
  root.m_171324_("head").f_104205_=.09f+sway*.065f;
  root.m_171324_("head").f_104203_=-.16f+.08f*sway+(posture==Hunt.STARE?.18f:0f)-lean*.25f;
  root.m_171324_("collar").f_104203_=-lean*.3f;
  root.m_171324_("coat").f_104203_=-lean*.45f;
  root.m_171324_("left").f_104203_=-.16f+stride*.31f-lean*.9f;
  root.m_171324_("right").f_104203_=-.2f-stride*.31f-lean*.9f-swing;
  root.m_171324_("leftHand").f_104203_=-.19f+stride*.3f-lean*.7f;
  root.m_171324_("rightHand").f_104203_=-.28f-stride*.3f-lean*.7f-swing*.8f;
  root.m_171324_("leftLeg").f_104203_=-stride*.43f+(posture==Hunt.JUMP_POSE?.35f:0f);
  root.m_171324_("rightLeg").f_104203_=stride*.43f+(posture==Hunt.JUMP_POSE?.45f:0f);
  root.m_171324_("tail").f_104203_=.16f+sway*.055f;
  pose.m_252880_(0,2.5f+hop,0);
  pose.m_252781_(new Quaternionf().rotateY((float)Math.toRadians(180-facing)));
  pose.m_85841_(-1,-1,1);
  root.m_104301_(pose,buffers.m_6299_(RenderType.m_110458_(TEXTURE)),light,OverlayTexture.f_118083_);
 }
 @SubscribeEvent public static void render(RenderLevelStageEvent event){
  if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || timeout<=0)return;
  Minecraft mc=Minecraft.m_91087_();
  if(mc.f_91073_==null || mc.f_91074_==null || !Presence.Client.active(mc) || (Presence.Client.testing && !Presence.Client.preview))return;
  double blend=Math.min(1,(12-timeout+event.getPartialTick())*.25);
  double xx=prevX+(x-prevX)*blend, yy=prevY+(y-prevY)*blend,zz=prevZ+(z-prevZ)*blend;
  var camera=event.getCamera().m_90583_();
  var pose=event.getPoseStack();
  var buffers=mc.m_91269_().m_110104_();
  int light=LevelRenderer.m_109541_(mc.f_91073_,BlockPos.m_274561_(xx,yy+1,zz));
  pose.m_85836_();
  try{
   pose.m_85837_(xx-camera.f_82479_,yy-camera.f_82480_,zz-camera.f_82481_);
   if(mask==null)draw(pose,buffers,light,age+event.getPartialTick());
   else{
    mask.m_6034_(xx,yy+hop,zz);
    mask.f_19790_=xx;mask.f_19791_=yy+hop;mask.f_19792_=zz;
    mask.m_146922_(facing);
    mask.f_19859_=facing;
    mask.f_20883_=mask.f_20884_=mask.f_20885_=mask.f_20886_=facing;
    if(actAge>0){
     float progress=1f-actAge/(float)(act==Hunt.SWING?12:16);
     mask.f_267362_.m_267566_(Math.min(1f,progress*1.4f),.4f);
    }
    mc.m_91290_().m_114384_(mask,0,0,0,facing,event.getPartialTick(),pose,buffers,light);
   }
  }finally{pose.m_85849_();}
 }
}
