package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.machine.FangsuTicketUi;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.util.*;

/** Optional, server-only adapter to Fangsu MTR3 ticketing v2. No client classes or registrations. */
public final class FangsuFares {
    private static final String V2 = CityTickets.V2;
    private static final String NETWORK = "fangsu:default_mtr";
    private static final class Lazy {
        static final Api API = load();
        private static Api load() {
            if (!FangsuTicketUi.loaded()) return null;
            try { return new Api(); }
            catch (ReflectiveOperationException | LinkageError e) {
                LteLog.LOGGER.warn("[lte] Fangsu v2 ticket reader unavailable", e);
                return null;
            }
        }
    }
    private static final class Api {
        final Method isNative, read, gate;
        Api() throws ReflectiveOperationException {
            Class<?> cards = Class.forName(V2 + "TicketCards");
            isNative = cards.getMethod("isNative", ItemStack.class);
            read = cards.getMethod("read", ItemStack.class, Class.forName(V2 + "TicketDefinitions$Station"));
            gate = Class.forName(V2 + "TicketGate").getMethod("use", World.class, BlockPos.class,
                    PlayerEntity.class, Map.class, Runnable.class, int.class);
        }
    }
    private FangsuFares() {}
    public static boolean available() { return Lazy.API != null; }
    public static boolean holdsTicket(PlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        if (stack.isEmpty()) return false;
        if (stack.hasNbt() && stack.getNbt().contains("FangsuTicket")) return true;
        if (!available()) return false;
        try { return (boolean) Lazy.API.isNative.invoke(null, stack); }
        catch (ReflectiveOperationException | LinkageError e) {
            return stack.hasNbt() && stack.getNbt().contains("FangsuTicket");
        }
    }

    // A rejected card must never fall through to the ordinary MTR balance gate.
    public static void pass(World world, BlockPos pos, PlayerEntity player, boolean entrance, Runnable open) {
        if (world.isClient || !(player instanceof ServerPlayerEntity) || !player.isAlive() || player.isSpectator()) return;
        if (!available()) {
            player.sendMessage(Text.translatable("fare.mtrlte.error"), true);
            return;
        }
        Map<String, String> config = new HashMap<>();
        config.put("isExit", Boolean.toString(!entrance));
        config.put("ticketNetwork", NETWORK);
        try { Lazy.API.gate.invoke(null, world, pos, player, config, open, -1); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError e) { report(player, e); }
    }

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        return value.getClass().getField(name).get(value);
    }
    record Card(String name, String kind, int value, boolean inUse) {}
    static Card inspect(ServerPlayerEntity player) throws ReflectiveOperationException {
        if (!holdsTicket(player)) return null;
        if (!available()) throw new IllegalStateException("Fangsu v2 unavailable");
        // Query a copy so opening or cancelling the dialog cannot migrate a legacy item.
        Object c = Lazy.API.read.invoke(null, player.getMainHandStack().copy(), null);
        Object p = field(c, "product");
        String kind = ((Enum<?>) field(p, "kind")).name();
        int value = switch (kind) {
            case "IC" -> (int) field(c, "balance");
            case "ITINERARY" -> ((List<?>) field(p, "legs")).size() - ((Set<?>) field(c, "used")).size();
            case "DAY" -> (int) field(p, "validDays");
            default -> (int) field(c, "allowance");
        };
        return new Card((String) field(p, "name"), kind, value,
                field(c, "journey") != null || field(c, "permit") != null);
    }
    static void report(PlayerEntity player, Throwable error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        String key = cause.getMessage();
        if (key == null || !key.startsWith("msg.fangsu.ticketing.")) {
            LteLog.LOGGER.warn("[lte] Ticket service unavailable", error);
            key = "fare.mtrlte.error";
        }
        player.sendMessage(Text.translatable(key), true);
    }
}
