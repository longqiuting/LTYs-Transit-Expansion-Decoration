package dev.js.mtrheadlight.security;

import dev.js.mtrheadlight.dashboard.*;
import io.netty.buffer.Unpooled;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import java.util.Set;

/** Run on the named development classpath after Minecraft's registries have initialized. */
public final class CheckAirportGate {
    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    public static void run() {
        for (int t=0;t<=101;t++) {
            int stage=AirportGateEntity.decision(AirportGate.SCAN,t,false);
            check(stage==(t<100?AirportGate.SCAN:AirportGate.OPEN),"5 second check at "+t);
            int alarm=AirportGateEntity.decision(AirportGate.SCAN,t,true);
            check(alarm==(t<6?AirportGate.SCAN:AirportGate.ALERT),"alarm at "+t);
            check(!AirportGate.raised(true,alarm),"exit interlock");
        }
        check(AirportGateEntity.decision(AirportGate.ALERT,200,false)==AirportGate.ALERT,"retreat required");
        check(AirportGateEntity.decision(AirportGate.OPEN,101,true)==AirportGate.ALERT,"last moment item");
        for(var f:net.minecraft.util.math.Direction.Type.HORIZONTAL) {
            var block=new AirportGate();
            var front=block.getDefaultState().with(AirportGate.FACING,f);
            var back=front.with(AirportGate.REAR,true);
            var origin=net.minecraft.util.math.BlockPos.ORIGIN;
            check(AirportGate.pair(front,back) && AirportGate.controller(back,origin.offset(f.getOpposite())).equals(origin),"pair");
            check(AirportGateEntity.depth(f,-f.getOffsetX()*.5,-f.getOffsetZ()*.5)==16,"depth");
            var gate=new AirportGateEntity(origin,front);
            for(int t=0;t<140;t++) {
                int stage=t<10 || t>=120?AirportGate.IDLE:t<110?AirportGate.SCAN:AirportGate.OPEN;
                gate.animate(stage,t);
                check(gate.angle(0)==0 || gate.angle(1)==0,"both doors open");
                if(t==20)check(gate.angle(0)==0 && gate.angle(1)==0,"not closed");
                if(t==118)check(gate.angle(1)==90,"not released");
                if(t==139)check(gate.angle(0)==90,"not reset");
            }
        }
        System.out.println("PASS: scan timer, rejection latch, four directions, door interlock and reset");
        var defaults = AirportRules.DEFAULT;
        check(defaults.ids().size() == 5 && defaults.validItems(), "default list");
        var inv = new SimpleInventory(41);
        inv.setStack(1, new ItemStack(Items.APPLE));
        check(defaults.firstMatch(inv).isEmpty(), "ordinary item");
        for (var item : new net.minecraft.item.Item[]{Items.TNT, Items.GUNPOWDER, Items.FLINT_AND_STEEL,
                Items.LAVA_BUCKET, Items.END_CRYSTAL}) {
            for (int slot : new int[]{0, 10, 36, 40}) {
                var stack = new ItemStack(item);
                inv.setStack(slot, stack);
                check(defaults.firstMatch(inv) == stack, "slot " + slot + " " + item);
                check(inv.getStack(slot) == stack && stack.getCount() == 1, "must not confiscate");
                inv.removeStack(slot);
            }
        }
        var empty = new AirportRules(Set.of());
        var local = new AirportRules(Set.of(new Identifier("minecraft:apple")));
        check(!local.firstMatch(inv).isEmpty(), "custom entry");
        check(AirportRules.readNbt(new NbtCompound()).equals(defaults), "missing rules");
        for (AirportRules rules : new AirportRules[]{empty, local, defaults}) {
            var tag = new NbtCompound();
            rules.writeNbt(tag);
            check(AirportRules.readNbt(tag).equals(rules), "gate reload");
            var dash = new DashboardSettings();
            dash.setGatesAlwaysOpen(true);
            dash.setAirportRules(rules);
            check(dash.effectiveAirportRules(local).equals(local), "override off");
            dash.setAirportOverride(true);
            var buf = new PacketByteBuf(Unpooled.buffer());
            try {
                dash.writeBuf(buf);
                var read = DashboardSettings.readBuf(buf);
                check(!buf.isReadable() && read.gatesAlwaysOpen(), "packet boundary");
                var applied = new DashboardSettings();
                applied.copyEditableFrom(read.copy());
                applied.writeNbt(tag);
                var saved = new DashboardSettings();
                saved.readNbt(tag);
                check(saved.effectiveAirportRules(local).equals(rules), "global persistence");
                saved.setAirportOverride(false);
                check(saved.effectiveAirportRules(local).equals(local), "local restoration");
                var tail = new PacketByteBuf(Unpooled.buffer());
                tail.writeBoolean(true);
                rules.writeBuf(tail);
                buf.resetReaderIndex();
                buf.writerIndex(buf.writerIndex() - tail.readableBytes());
                tail.release();
                applied.copyEditableFrom(DashboardSettings.readBuf(buf));
                check(applied.airportOverride() && applied.airportRules().equals(rules), "legacy save");
            } finally { buf.release(); }
        }
        check(!new AirportRules(Set.of(new Identifier("minecraft:air"))).validItems(), "air");
        check(!new AirportRules(Set.of(new Identifier("test:missing"))).validItems(), "unknown item");
        for (int count : new int[]{-1, AirportRules.LIMIT + 1}) {
            var buf = new PacketByteBuf(Unpooled.buffer());
            buf.writeVarInt(count);
            try { AirportRules.readBuf(buf); throw new AssertionError("invalid size"); }
            catch (IllegalArgumentException expected) { /* rejected */ }
            finally { buf.release(); }
        }
        System.out.println("PASS: defaults x 4 slots, preservation, custom/empty, save/reload, global overrides, old packets, invalid entries");
    }
}
