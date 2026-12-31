package dev.js.mtrheadlight.security;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

final class AirportNet {
    static final Identifier ID = new Identifier("mtrlte", "xiangan_security_config");
    private record Editor(WeakReference<AirportGateEntity> gate, AirportRules original, long expires) {}
    private static final Map<ServerPlayerEntity, Editor> EDITORS = new WeakHashMap<>();

    private AirportNet() {}

    private static AirportGateEntity target(ServerPlayerEntity player, BlockPos pos) {
        var world = player.getWorld();
        if (!player.isAlive() || player.isSpectator() || !player.canModifyBlocks()
                || !player.isHolding(mtr.Items.BRUSH.get()) || !pos.isWithinDistance(player.getPos(), 8)
                || !world.isChunkLoaded(pos) || !world.canPlayerModifyAt(player, pos)
                || !(world.getBlockState(pos).getBlock() instanceof AirportGate) || world.getBlockState(pos).get(AirportGate.REAR)) return null;
        return world.getBlockEntity(pos) instanceof AirportGateEntity gate ? gate : null;
    }

    static void open(ServerPlayerEntity player, BlockPos pos) {
        AirportGateEntity gate = target(player, pos);
        if (gate == null || !ServerPlayNetworking.canSend(player, ID)) return;
        EDITORS.put(player, new Editor(new WeakReference<>(gate), gate.local(), player.getWorld().getTime() + 12000));
        ServerPlayNetworking.send(player, ID, packet(pos, gate.local()));
    }

    static PacketByteBuf packet(BlockPos pos, AirportRules rules) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(pos);
        rules.writeBuf(buf);
        return buf;
    }

    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
            try {
                BlockPos pos = buf.readBlockPos();
                AirportRules rules = AirportRules.readBuf(buf);
                if (!buf.isReadable()) server.execute(() -> save(player, pos, rules));
            } catch (RuntimeException malformed) {
                // Discard truncated or oversized edits without modifying the block.
            }
        });
    }

    private static void save(ServerPlayerEntity player, BlockPos pos, AirportRules rules) {
        Editor editor = EDITORS.remove(player);
        AirportGateEntity gate = target(player, pos);
        if (editor == null || gate == null || editor.gate().get() != gate || !editor.original().equals(gate.local())
                || player.getWorld().getTime() > editor.expires() || !rules.validItems()) {
            player.sendMessage(Text.translatable("message.mtrlte.airport.invalid"), true);
            return;
        }
        gate.setLocal(rules);
        player.sendMessage(Text.translatable("message.mtrlte.airport.saved", rules.ids().size()), true);
    }
}
