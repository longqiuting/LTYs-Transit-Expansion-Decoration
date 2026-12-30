package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.EnumMap;
import java.util.function.Consumer;

/** One independently keyed leaf, aligned and stacked like its matching return wall. */
final class StandaloneEnd extends ManualGate {
    static Block headerBlock(XiamenLine line) { return HIGH.get(line).escapeLeft(); }
    private record Parts(Block corner, StandaloneEnd left, StandaloneEnd right, EscapeDoor escapeLeft, EscapeDoor escapeRight, EscapeDoor wideLeft, EscapeDoor wideRight) {}
    private static final EnumMap<XiamenLine,Parts> HIGH = new EnumMap<>(XiamenLine.class);
    private static final EnumMap<XiamenLine,Parts> LOW_SETS = new EnumMap<>(XiamenLine.class);
    static final IntProperty LABEL = IntProperty.of("label",0,3);
    static final float JAMB=1.7f;

    static boolean fixed(Block b) {
        return b instanceof XiamenPsdBlocks.GlassEnd h && h.fixedCorner
                || b instanceof XiamenPsdBlocks.ApgEnd l && l.fixedCorner;
    }

    static void registerSets() {
        for (var line : XiamenLine.values()) {
            HIGH.put(line,registerParts(line,false));
            if (XiamenObjects.set(line).apgEnd!=null) LOW_SETS.put(line,registerParts(line,true));
        }
    }

    private static Parts registerParts(XiamenLine line,boolean low) {
        String prefix=low?"apg_":"psd_";
        var id=new Identifier("mtrlte",line.id(prefix+"corner_"));
        Block corner=!low ? new XiamenPsdBlocks.GlassEnd(line,true)
                : line==XiamenLine.FZ ? new XiamenPsdBlocks.FuzhouEnd(true) : new XiamenPsdBlocks.ApgEnd(line,true);
        Registry.register(Registries.BLOCK,id,corner);
        Registry.register(Registries.ITEM,id,new PsdAPGItem(corner,
                low?PsdAPGItem.Kind.APG_END:PsdAPGItem.Kind.END,new Item.Settings()));
        String base=line.id(prefix+"end_gate_");
        return new Parts(corner,gate(line,low,true,base+"_left"),gate(line,low,false,base+"_right"),
                EscapeDoor.register(line,low,true,false), EscapeDoor.register(line,low,false,false),
                EscapeDoor.register(line,low,true,true), EscapeDoor.register(line,low,false,true));
    }

    private static StandaloneEnd gate(XiamenLine line,boolean low,boolean left,String name) {
        var id=new Identifier("mtrlte",name);
        var gate=Registry.register(Registries.BLOCK,id,new StandaloneEnd(line,low,left));
        registerItem(id,gate);
        return gate;
    }

    static void forEachPart(Consumer<Block> consumer) {
        for(var sets:java.util.List.of(HIGH,LOW_SETS)) for(var parts:sets.values()) {
            consumer.accept(parts.corner);
            consumer.accept(parts.left);
            consumer.accept(parts.right);
            consumer.accept(parts.escapeLeft);
            consumer.accept(parts.escapeRight);
            consumer.accept(parts.wideLeft);
            consumer.accept(parts.wideRight);
        }
    }

    static void addItems(ItemGroup.Entries entries,XiamenLine line,boolean low) {
        var parts=(low?LOW_SETS:HIGH).get(line);
        entries.add(parts.corner);
        entries.add(parts.left);
        entries.add(parts.right);
        entries.add(parts.escapeLeft);
        entries.add(parts.escapeRight);
        entries.add(parts.wideLeft);
        entries.add(parts.wideRight);
    }

    private StandaloneEnd(XiamenLine line,boolean low,boolean left) {
        super(line,low,left,JAMB);
        setDefaultState(getDefaultState().with(LABEL,0));
    }

    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        super.appendProperties(b);
        b.add(LABEL);
    }

    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit) {
        var item=player.getStackInHand(hand);
        if (low && item.isOf(mtr.Items.BRUSH.get())) {
            var base=p.down(s.get(PART));var lower=w.getBlockState(base);
            if(player.isSpectator() || !player.canModifyBlocks() || !w.canPlayerModifyAt(player,base) || !lower.isOf(this))return ActionResult.FAIL;
            if(!w.isClient)w.setBlockState(base,lower.cycle(LABEL),NOTIFY_LISTENERS);
            return ActionResult.success(w.isClient);
        }
        if (!low && s.get(PART)==2 && item.isOf(mtr.Items.BRUSH.get())) {
            if (!w.isClient) w.setBlockState(p,s.cycle(LABEL),NOTIFY_LISTENERS);
            return ActionResult.success(w.isClient);
        }
        return super.onUse(s,w,p,player,hand,hit);
    }
}
