package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.bind.MtrBalance;
import dev.js.mtrheadlight.xiamen.machine.XiamenBalanceMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenRecyclingBlock;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/** Each dialog is a single-use server-side list. Clients only echo a dialog id and a row number. */
public final class FareService {
    static final Identifier CHANNEL = new Identifier("mtrlte", "fare_service");
    private static final Map<ServerPlayerEntity, Session> SESSIONS = new WeakHashMap<>();
    private enum Action { CARDS, RECYCLE, MTR }
    private record Choice(Text label, Action action) {}
    private record Session(UUID id, long expires, Identifier dimension, BlockPos pos, BlockState state,
                           ItemStack held, List<Choice> choices) {}
    private FareService() {}

    public static void register() {
        CityTickets.register();
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buf, responseSender) -> {
            UUID id = buf.readUuid();
            int row = buf.readVarInt();
            server.execute(() -> accept(player, id, row));
        });
    }
    static Text label(String key, Object... args) { return Text.translatable("fare.mtrlte." + key, args); }

    public static void open(ServerPlayerEntity player, BlockPos pos) {
        SESSIONS.remove(player);
        World world = player.getWorld();
        BlockState state = world.getBlockState(pos);
        List<Choice> choices = new ArrayList<>();
        Text title, detail;
        try {
            if (state.getBlock() instanceof XiamenBalanceMachineBlock machine) {
                title = machine.getName();
                FangsuFares.Card card = FangsuFares.inspect(player);
                detail = card == null ? label("hint") : label("card", card.name(),
                        label(card.kind(), card.value()), label(card.inUse() ? "inside" : "outside"));
                if (CityTickets.usesV2()) choices.add(new Choice(label("cards"), Action.CARDS));
                choices.add(new Choice(label("mtr"), Action.MTR));
            } else if (state.getBlock() instanceof XiamenRecyclingBlock || state.getBlock() instanceof XiamenRecyclingBlock.Plain) {
                FangsuFares.Card card = FangsuFares.inspect(player);
                if (card == null || !card.kind().equals("SINGLE") || card.inUse()) {
                    player.sendMessage(label("reject"), true);
                    return;
                }
                title = label("recycle");
                detail = label("warning", card.name(), card.value());
                choices.add(new Choice(label("discard"), Action.RECYCLE));
            } else return;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FangsuFares.report(player, e);
            return;
        }
        UUID id = UUID.randomUUID();
        SESSIONS.put(player, new Session(id, System.currentTimeMillis() + 30000L, world.getRegistryKey().getValue(),
                pos.toImmutable(), state, player.getMainHandStack().copy(), List.copyOf(choices)));
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(id);
        buf.writeText(title);
        buf.writeText(detail);
        buf.writeInt(MtrBalance.get(world, player));
        buf.writeVarInt(choices.size());
        for (Choice c : choices) buf.writeText(c.label);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    private static void accept(ServerPlayerEntity player, UUID id, int row) {
        Session s = SESSIONS.get(player);
        if (s == null || !s.id.equals(id)) return;
        SESSIONS.remove(player);
        if (row < 0 || row >= s.choices.size()) return;
        World world = player.getWorld();
        if (System.currentTimeMillis() > s.expires || !player.isAlive() || player.isSpectator()
                || !world.getRegistryKey().getValue().equals(s.dimension)
                || player.squaredDistanceTo(s.pos.getX()+.5, s.pos.getY()+.5, s.pos.getZ()+.5) > 36
                || world.getBlockState(s.pos) != s.state || !ItemStack.areEqual(s.held, player.getMainHandStack())) {
            player.sendMessage(label("expired"), true);
            return;
        }
        Choice choice = s.choices.get(row);
        try {
            switch (choice.action) {
                case MTR -> mtr.packet.PacketTrainDataGuiServer.openTicketMachineScreenS2C(world, player);
                case RECYCLE -> {
                    var card = FangsuFares.inspect(player);
                    if (card == null || card.inUse() || !card.kind().equals("SINGLE")) return;
                    player.getMainHandStack().decrement(1);
                    player.getInventory().markDirty();
                    player.sendMessage(label("recycled"), true);
                }
                case CARDS -> {
                    if (s.state.getBlock() instanceof XiamenBalanceMachineBlock) FangsuMachines.open(player, s.pos);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) { FangsuFares.report(player, e); }
    }
}
