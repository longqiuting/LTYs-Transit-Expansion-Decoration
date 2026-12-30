package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.MtrTicketMachineBlock;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineBlock;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineBlockEntity;
import dev.js.mtrheadlight.xiamen.machine.XiamenBalanceMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.LinkedHashSet;
import java.util.function.Supplier;

/** Adapt LTED devices to Fangsu's native shop and card screens without installing entities in the world. */
public final class FangsuMachines {
    private FangsuMachines() {}

    public static void open(ServerPlayerEntity player, BlockPos pos) {
        if (player.isSpectator() || !player.isAlive()) return;
        try {
            // Fangsu owns the session, device distance checks, station list, quotes and settlement.
            Class.forName(CityTickets.V2 + "TicketPackets").getMethod("open", ServerPlayerEntity.class, BlockPos.class, boolean.class)
                    .invoke(null, player, pos, false);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FangsuFares.report(player, e);
        }
    }

    /** Re-evaluate mode and city for each packet, including after reconfiguration or removal. */
    public static BlockEntity at(World world, BlockPos pos) {
        BlockEntity original = world.getBlockEntity(pos);
        BlockState state = world.getBlockState(pos);
        boolean cards = state.getBlock() instanceof XiamenBalanceMachineBlock;
        String city;
        if (cards && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.LOWER) {
            city = null;
        } else if (state.getBlock() instanceof FuzhouMachineBlock && FuzhouMachineBlock.isUpper(state)
                && original instanceof FuzhouMachineBlockEntity fz && fz.mode() == FuzhouMachineBlockEntity.MODE_FANGSU) {
            city = "fuzhou";
        } else if (state.getBlock() instanceof XiamenTicketMachineBlock machine
                && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.LOWER
                && machine.uiOf(state) == XiamenTicketMachineBlock.TicketUi.FANGSU) {
            city = machine instanceof MtrTicketMachineBlock regional
                    ? (regional.ticketKind() == TicketMachineDefaults.SHENZHEN ? "shenzhen" : "fangsu") : "xiamen";
        } else return original;
        try {
            return device(pos, cards, city);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LteLog.LOGGER.warn("[lte] Cannot adapt ticket machine at " + pos, e);
            return original;
        }
    }

    private static BlockEntity device(BlockPos pos, boolean cards, String city) throws ReflectiveOperationException {
        Class<?> blocks = Class.forName("com.fangsu.blocks.ModBlocks");
        Supplier<?> supplier = (Supplier<?>) blocks.getField(cards ? "BLOCK_CARD_MACHINE" : "BLOCK_TICKET_MACHINE").get(null);
        BlockState state = ((Block) supplier.get()).getDefaultState();
        Class<?> type = Class.forName("com.fangsu.blockEntities.BlockEntityTicketMachine");
        BlockEntity entity = (BlockEntity) type.getConstructor(BlockPos.class, BlockState.class).newInstance(pos, state);
        Object config = type.getField("ticketConfig").get(entity);
        // Stable order matters: Fangsu compares the serialized device configuration on confirmation.
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (cards) ids.addAll(CityTickets.cards());
        else for (String id : CityTickets.products(city))
            if (!CityTickets.cards().contains(id)) ids.add(id);
        config.getClass().getField("products").set(config, ids);
        return entity;
    }
}
