import sys
sys.path.insert(0,'work')
exec(open('work/map5.py').read().split('for c,methods')[0])
for c,methods in {'world.level.Level':'explode|destroyBlock|isClientSide|addFreshEntity|getGameRules','world.entity.Entity':'getYRot|isAlive|hurt|blockPosition|setPos|isRemoved','world.level.block.state.BlockBehaviour$BlockStateBase':'is|isAir|canOcclude|isSolidRender|isCollisionShapeFullBlock','world.level.GameRules':'RULE_MOBGRIEFING|getBoolean','world.level.block.Blocks':'STONE|DIRT|COBBLESTONE|GRAVEL|TNT','world.level.Level$ExplosionInteraction':'NONE|TNT','world.entity.item.PrimedTnt':'setFuse|getFuse','world.entity.LivingEntity':'hurt','world.damagesource.DamageSources':'magic|generic','world.entity.player.Player':'isCreative','client.sounds.SoundManager':'stop|isActive','client.resources.sounds.SimpleSoundInstance':'forUI','world.level.LevelReader':'hasChunkAt','world.level.LevelAccessor':'destroyBlock','world.level.LevelWriter':'destroyBlock','world.level.LevelHeightAccessor':'isOutsideBuildHeight','world.level.block.state.BlockState':'is','world.entity.EntityType':'TNT','world.level.Level':'explode|destroyBlock|isClientSide|addFreshEntity|getGameRules|damageSources|playSound','world.level.block.state.StateHolder':'getValue','world.level.block.state.BlockBehaviour$BlockStateBase':'is|isAir|canOcclude|isSolidRender|isCollisionShapeFullBlock'}.items():
 part=m.split('\nnet.minecraft.'+c+' -> ')[1].split('\n')
 ob=part[0][:-1].replace('.','/')
 if '\n'+ob+' ' not in data:continue
 group=data.split('\n'+ob+' ')[1].split('\n')
 group=group[:next((i for i,l in enumerate(group) if i>0 and l and not l.startswith('\t')),len(group))]
 for l in part[1:]:
  if not l.startswith((' ','#')):break
  if not re.search(' ('+methods+')(?:\\(| )',l):continue
  name=l.split(' -> ')[-1]
  print(c.split('.')[-1],l.split(' -> ')[0].split(' ')[-1][:35],[(a.strip().split()[1:3]) for a in group if a.startswith('\t'+name+' ') and (('(' in l)==('(' in a))][:10])
