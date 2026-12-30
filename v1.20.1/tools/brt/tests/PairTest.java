package dev.js.mtrheadlight.xiamen.fangsu;
import net.minecraft.SharedConstants;
import net.minecraft.Bootstrap;
import net.minecraft.block.*;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.util.math.*;
import net.minecraft.state.property.Properties;
import mtr.block.IBlock;
public class PairTest {
 static void check(boolean flag,String why){if(!flag)throw new AssertionError(why);}
 static net.minecraft.world.BlockView column(BlockState... states){
  var view=net.minecraft.world.BlockView.class;
  return (net.minecraft.world.BlockView)java.lang.reflect.Proxy.newProxyInstance(view.getClassLoader(),new Class<?>[]{view},(obj,method,args)->{
   if(method.getName().equals("getBlockState")){
    int y=((BlockPos)args[0]).getY();return y>=0 && y<states.length ? states[y] : Blocks.AIR.getDefaultState();
   }
   if(method.getName().equals("getBlockEntity"))return null;
   throw new UnsupportedOperationException(method.getName());
  });
 }
 public static void main(String[] args)throws Exception {
  SharedConstants.createGameVersion();var init=Bootstrap.class.getDeclaredField("initialized");init.setAccessible(true);init.set(null,true);var reg=net.minecraft.registry.Registries.BLOCK;var air=Blocks.AIR;
  var doors=FangsuPsdDef.load().stream().filter(d->d.kind()==FangsuPsdDef.Kind.SCREENDOOR).map(FangsuPsdDoorBlock::new).toList();
  int checks=0;
  for(var d:doors){
   String other=d.def().id().replace(d.left?"_left":"_right",d.left?"_right":"_left");
   d.partner=doors.stream().filter(e->e.def().id().equals(other)).findFirst().orElseThrow();
   for(Direction f:Direction.Type.HORIZONTAL)for(DoubleBlockHalf half:DoubleBlockHalf.values()){
    var s=d.getDefaultState().with(Properties.HORIZONTAL_FACING,f).with(IBlock.HALF,half).with(d.PAIRED,true);
    var n=d.partner.getDefaultState().with(Properties.HORIZONTAL_FACING,f).with(IBlock.HALF,half).with(d.PAIRED,true);
    var direction=IBlock.getSideDirection(s);var base=new BlockPos(11,77,-4);var here=(d.left?base:base.offset(f.rotateYClockwise())).up(half==DoubleBlockHalf.UPPER?1:0);
    check(d.anchor(s,here).equals(base),"anchor");check(BrtUpper.base(s)==(d.def().id().contains("_high_") && half==DoubleBlockHalf.LOWER),"column");
    check(d.getStateForNeighborUpdate(s,direction,n,null,here,here.offset(direction))==s,"valid neighbour");
    check(d.getStateForNeighborUpdate(s,direction,Blocks.AIR.getDefaultState(),null,here,here.offset(direction)).isAir(),"detach");
    check(!d.getStateForNeighborUpdate(s,direction.getOpposite(),Blocks.AIR.getDefaultState(),null,here,here.offset(direction.getOpposite())).isAir(),"unrelated neighbour");
    check(!d.getStateForNeighborUpdate(s.with(d.PAIRED,false),direction,Blocks.AIR.getDefaultState(),null,here,here.offset(direction)).isAir(),"legacy");
    checks++;
   }
  }
  var ctx=ShapeContext.absent();
  var endClass=Class.forName("dev.js.mtrheadlight.xiamen.BrtEnd");
  var classify=FangsuPsdGlassBlock.class.getDeclaredMethod("kindAt",net.minecraft.world.BlockView.class,BlockPos.class,Direction.class);classify.setAccessible(true);
  var side=endClass.getDeclaredMethod("trackSide",BlockState.class);side.setAccessible(true);
  var kinds=Class.forName(endClass.getName()+"$Kind");
  var endCtor=endClass.getDeclaredConstructor(boolean.class,kinds);endCtor.setAccessible(true);
  var fasciaClass=Class.forName("dev.js.mtrheadlight.xiamen.BrtFitting$Fascia");
  var fc=fasciaClass.getDeclaredConstructor();fc.setAccessible(true);var fascia=(Block)fc.newInstance();
  var attached=(net.minecraft.state.property.BooleanProperty)fascia.getStateManager().getProperty("attached");
  var stairCtor=Class.forName("dev.js.mtrheadlight.xiamen.StationStair").getDeclaredConstructor();stairCtor.setAccessible(true);
  var stair=(Block)stairCtor.newInstance();
  int sections=0;
  var uc=BrtUpper.class.getDeclaredConstructor();uc.setAccessible(true);var proxy=uc.newInstance();
  var bf=BrtUpper.class.getDeclaredField("block");bf.setAccessible(true);bf.set(null,proxy);
  var level=(net.minecraft.state.property.IntProperty)proxy.getStateManager().getProperty("level");
  var lower=proxy.getDefaultState().with(level,1);var upper=lower.with(level,2);
  var glass=new FangsuPsdGlassBlock(FangsuPsdGlassDef.load().get(0));
  for(Direction f:Direction.Type.HORIZONTAL){
    var cover=fascia.getDefaultState().with(attached,true).with(Properties.HORIZONTAL_FACING,f);
    var roots=new java.util.ArrayList<BlockState>();roots.add(glass.getDefaultState().with(Properties.HORIZONTAL_FACING,f));
    for(var d:doors)if(BrtUpper.high(d))roots.add(d.getDefaultState().with(Properties.HORIZONTAL_FACING,f).with(IBlock.HALF,DoubleBlockHalf.LOWER));
    for(var root:roots){
      var middle=root.isOf(glass)?lower:root.with(IBlock.HALF,DoubleBlockHalf.UPPER);
      for(boolean covered:new boolean[]{true,false}){
        var w=column(root,middle,upper,covered?cover:air.getDefaultState());
        var p=BlockPos.ORIGIN.up(2);
        var hit=proxy.getOutlineShape(upper,w,p,ctx);var block=proxy.getCollisionShape(upper,w,p,ctx);
        check(hit.getMax(Direction.Axis.Y)==(covered?1:.5)&&block.getMax(Direction.Axis.Y)==(covered?1:.5),"glass/door split");
        check(hit.getMin(Direction.Axis.Y)==0&&block.getMin(Direction.Axis.Y)==0,"glass/door bottom");
      }
    }
    var ss=stair.getDefaultState().with(Properties.HORIZONTAL_FACING,f);
    var profile=stair.getOutlineShape(ss,null,BlockPos.ORIGIN,ctx);
    for(int k=0;k<4;k++){
      double u=(k*4-6)/16.;double height=profile.getEndingCoord(Direction.Axis.Y,.5+u*f.getOffsetZ(),.5+u*f.getOffsetX());
      check(Math.abs(height-(k+1)*.25)<.0001,"stair "+f+" "+k+" "+height);
    }
    for(var kind:kinds.getEnumConstants())for(boolean left:new boolean[]{true,false}){
      if(kind.toString().equals("WALL")&&!left)continue;
      var b=(Block)endCtor.newInstance(left,kind);var part=(net.minecraft.state.property.IntProperty)b.getStateManager().getProperty("part");
      var base=b.getDefaultState().with(part,0).with(Properties.HORIZONTAL_FACING,f);
      check(classify.invoke(null,column(base),BlockPos.ORIGIN,f).equals(FangsuPsdGlassDef.SCREENDOOR_GLASS),"join with glass");
      check(classify.invoke(null,column(base),BlockPos.ORIGIN,f.getOpposite()).equals(FangsuPsdGlassDef.NULL),"facing mismatch");
      var track=kind.toString().startsWith("CORNER")?(left?f.rotateYCounterclockwise():f.rotateYClockwise()):f;
      check(side.invoke(b,base)==track,"track side");
      for(boolean open:new boolean[]{false,true})for(int n=0;n<3;n++){
        var state=b.getDefaultState().with(part,n).with(Properties.HORIZONTAL_FACING,f).with(Properties.OPEN,open);
        var shape=b.getCollisionShape(state,null,BlockPos.ORIGIN,ctx);
        if(open){
          var closed=b.getCollisionShape(state.with(Properties.OPEN,false),null,BlockPos.ORIGIN,ctx);
          boolean moves=net.minecraft.util.shape.VoxelShapes.matchesAnywhere(shape,closed,net.minecraft.util.function.BooleanBiFunction.NOT_SAME);
          check(moves==kind.toString().endsWith("GATE"),"moving sections "+kind);
        }
        sections++;
        check(shape.getMin(Direction.Axis.Y)==0&&shape.getMax(Direction.Axis.Y)==(n==2?.5:1),"end height");
        if(n==2){
          var top=fascia.getDefaultState().with(attached,true).with(Properties.HORIZONTAL_FACING,f);
          var view=column(state.with(part,0),state.with(part,1),state,top);
          var full=b.getCollisionShape(state,view,BlockPos.ORIGIN.up(2),ctx);
          var header=fascia.getOutlineShape(top,view,BlockPos.ORIGIN.up(3),ctx);
          check(full.getMax(Direction.Axis.Y)==1&&header.getMax(Direction.Axis.Y)==1,"header height");
          var axis=f.getAxis();
          check(Math.abs(header.getMax(axis)-header.getMin(axis)-(kind.toString().startsWith("CORNER")?15.6:5.2)/16)<1e-6,"header footprint");
          check(fascia.getStateForNeighborUpdate(top,Direction.DOWN,state,null,null,null)==top,"attached");
          check(fascia.getStateForNeighborUpdate(top,Direction.DOWN,air.getDefaultState(),null,null,null).isAir(),"removed");
          var single=top.with(attached,false);check(fascia.getStateForNeighborUpdate(single,Direction.DOWN,air.getDefaultState(),null,null,null)==single,"standalone");
        }
      }
    }
  }
  var processor=Class.forName("dev.js.mtrheadlight.xiamen.machine.XiamenBalanceMachineBlock").getDeclaredConstructor(AbstractBlock.Settings.class,boolean.class);
  processor.setAccessible(true);var terminal=(Block)processor.newInstance(AbstractBlock.Settings.create(),true);
  for(Direction dir:Direction.Type.HORIZONTAL)for(var half:DoubleBlockHalf.values()){
    var state=terminal.getDefaultState().with(Properties.HORIZONTAL_FACING,dir).with(Properties.DOUBLE_BLOCK_HALF,half);
    var outline=terminal.getOutlineShape(state,null,BlockPos.ORIGIN,ctx);
    var axis=dir.getAxis();var boxes=outline.getBoundingBoxes();
    check(boxes.size()>1,"terminal profile");
    // Minecraft may split the union along the depth axis. Measure its outer surface at each height.
    for(int i=0;i<8;i++){
      double y=(i+.5)/8,rear=1;
      for(var box:boxes)if(box.minY<=y && box.maxY>=y)
        rear=Math.min(rear,dir.getDirection()==Direction.AxisDirection.POSITIVE?box.getMin(axis):1-box.getMax(axis));
      check(Math.abs(rear*16-1.3)<1e-5,"terminal rear "+dir+half);
    }
  }
  System.out.println("Terminal collision profiles, track sides, glass joins and moving vs fixed panels OK");
  check(sections==168,"end coverage");System.out.println(sections+" end-door sections, 16 stair treads and fascia lifecycle OK");
  check(checks==48,"coverage");System.out.println("Checked "+checks+" directional pair states");
 }
}


