package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;
import net.minecraft.block.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import static net.minecraft.state.property.Properties.HORIZONTAL_FACING;

/** Only the selector tags a flat span as adjustable. A turn may be placed first, last or mid-run. */
enum RailJoin {
    WALL("railing_wall_flat","railing_wall_corner","railing_wall_corner_2"),
    GLASS("railing_glass_flat","railing_glass_corner","railing_glass_corner_2"),
    SHEET("brt_perforated","brt_perforated_inner_corner","brt_perforated_corner"),
    TUBE("station_handrail_flat","station_handrail_corner","station_handrail_corner"),
    BRT("eyecandy_xiamen_brt_railing_middle","eyecandy_xiamen_brt_railing_corner","eyecandy_xiamen_brt_railing_corner");

    private final Identifier flat,inside,outside;
    RailJoin(String span,String inner,String outer){
        flat=id(span);inside=id(inner);outside=id(outer);
    }
    private static Identifier id(String name){return new Identifier("mtrlte",name);}
    private static Identifier key(BlockState state){return Registries.BLOCK.getId(state.getBlock());}
    private static boolean auto(BlockState s){return s.contains(RailHeight.AUTO) && s.get(RailHeight.AUTO);}
    private boolean matches(BlockState state,boolean low){
        if(RailHeight.low(state)!=low)return false;
        var k=key(state);
        if(flat.equals(k))return true;
        if(this!=BRT || !k.getNamespace().equals("mtrlte"))return false;
        return switch(k.getPath()){
            case "eyecandy_xiamen_brt_railing_left","eyecandy_xiamen_brt_railing_right","eyecandy_xiamen_brt_railing_middle_plain"->true;
            default->false;
        };
    }
    private static RailJoin family(BlockState s){
        for(var f:values())if(f.matches(s,RailHeight.low(s)))return f;
        return null;
    }
    private static BlockState near(World w,BlockPos p){return w.isChunkLoaded(p)?w.getBlockState(p):Blocks.AIR.getDefaultState();}
    private boolean along(Direction face,Direction side){return (face.getAxis()==side.getAxis())==(this==TUBE);}
    static BlockState prepare(ItemPlacementContext ctx,BlockState s){
        if(s==null || !s.contains(RailHeight.AUTO))return s;
        var family=family(s);if(family==null)return s;
        s=s.with(RailHeight.AUTO,true);
        // A click on the end cap should continue the previous rail, even when looking along it.
        for(var side:Direction.Type.HORIZONTAL){
            var n=near(ctx.getWorld(),ctx.getBlockPos().offset(side));
            if(family.matches(n,RailHeight.low(s)) && family.along(n.get(HORIZONTAL_FACING),side)){
                return s.with(HORIZONTAL_FACING,n.get(HORIZONTAL_FACING));
            }
        }
        return s;
    }
    static void connect(ItemPlacementContext ctx){
        var world=ctx.getWorld();var p=ctx.getBlockPos();var placed=near(world,p);
        var family=family(placed);if(family==null)return;
        family.turn(world,p,ctx.getPlayer());
        for(var side:Direction.Type.HORIZONTAL)family.turn(world,p.offset(side),ctx.getPlayer());
    }
    private static boolean editable(World w,BlockPos p,net.minecraft.entity.player.PlayerEntity player){
        return w.getWorldBorder().contains(p) && (player==null || player.canModifyBlocks() && w.canPlayerModifyAt(player,p));
    }
    void turn(World world,BlockPos p,net.minecraft.entity.player.PlayerEntity player){
        var centre=near(world,p);boolean low=RailHeight.low(centre);
        if(!auto(centre) || !matches(centre,low) || !editable(world,p,player))return;
        for(var a:Direction.Type.HORIZONTAL){
            var b=a.rotateYClockwise();var pa=p.offset(a);var pb=p.offset(b);
            var first=near(world,pa);var second=near(world,pb);
            if(!matches(first,low) || !matches(second,low))continue;
            // Do not split a through run when a parallel fence or T junction is built beside it.
            if(matches(near(world,p.offset(a.getOpposite())),low) || matches(near(world,p.offset(b.getOpposite())),low))return;
            var u=first.get(HORIZONTAL_FACING);var v=second.get(HORIZONTAL_FACING);
            boolean fixedA=!auto(first)||matches(near(world,pa.offset(a)),low);
            boolean fixedB=!auto(second)||matches(near(world,pb.offset(b)),low);
            boolean inner=along(u,a) && (fixedA || !fixedB || !along(v,b))?u==b:v==a;
            Direction x=this==TUBE?a:inner?b:b.getOpposite(),z=this==TUBE?b:inner?a:a.getOpposite();
            boolean changeA=this==TUBE?!along(u,a):u!=x,changeB=this==TUBE?!along(v,b):v!=z;
            if(changeA && (fixedA || !editable(world,pa,player)) || changeB && (fixedB || !editable(world,pb,player)))return;
            var block=Registries.BLOCK.get(inner?inside:outside);if(block==Blocks.AIR)return;
            var face=this==TUBE || this==BRT?a:inner?b:a.getOpposite();
            var elbow=block.getDefaultState().with(HORIZONTAL_FACING,face).with(RailHeight.LOW,low);
            if(this==BRT)elbow=elbow.with(RailHeight.INNER,!inner);
            if(!world.setBlockState(p,elbow,Block.NOTIFY_ALL))return;
            if(changeA)world.setBlockState(pa,first.with(HORIZONTAL_FACING,x),Block.NOTIFY_ALL);
            if(changeB)world.setBlockState(pb,second.with(HORIZONTAL_FACING,z),Block.NOTIFY_ALL);
            return;
        }
    }
}
