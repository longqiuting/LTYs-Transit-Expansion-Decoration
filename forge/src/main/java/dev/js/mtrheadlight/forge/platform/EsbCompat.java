package dev.js.mtrheadlight.forge.platform;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import mtr.data.Siding;
import mtr.data.TrainServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * ESB（紧急停车按钮）的 Forge 兼容层。
 *
 * <p>Fabric 版依赖 MTR 3.6.7 新增的 {@code mtr.dispatch.*}（TrainDispatchService /
 * TrainDispatchAction / TrainDispatchResult / TrainDispatchStatus）。Forge 1.20.1 的
 * MTR 3.6.6.1 没有这些类，所以这里用本地枚举/记录 + 反射：
 * <ul>
 *   <li>{@link #available()} 运行期探测 {@code mtr.dispatch} 是否存在；</li>
 *   <li>{@link #execute} 存在时反射调用真正的服务，缺类时返回 UNSUPPORTED，
 *       调用方据此把按钮降级为「提示需要 MTR 3.6.7+」；</li>
 *   <li>{@link #trainsOf} / {@link #routeIdOf} 兼容 3.6.6.1 与 3.6.7 的
 *       {@code Siding} / {@code TrainServer} 差异（3.6.6.1 只有私有字段
 *       {@code trains} / {@code routeId}）。</li>
 * </ul>
 */
public final class EsbCompat {

    public enum Action {
        EMERGENCY_STOP,
        RESUME,
        HOLD,
        RELEASE_HOLD
    }

    public enum Status {
        OK,
        OTHER,
        RATE_LIMITED,
        SERVER_ERROR,
        UNSUPPORTED
    }

    public record Result(Status status, String detail) {
        public boolean ok() {
            return status == Status.OK;
        }
    }

    private static volatile int probe; // 0 = 未探测，1 = 有 mtr.dispatch，2 = 没有

    private EsbCompat() {
    }

    private static Class<?> find(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
        }
        try {
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context != null) {
                return Class.forName(name, false, context);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 运行期 MTR 是否提供 {@code mtr.dispatch}（3.6.7+）。 */
    public static boolean available() {
        int current = probe;
        if (current == 0) {
            current = find("mtr.dispatch.TrainDispatchService") != null ? 1 : 2;
            probe = current;
        }
        return current == 1;
    }

    /**
     * 反射调用 {@code mtr.dispatch.TrainDispatchService.execute(...)}；
     * 缺类返回 {@link Status#UNSUPPORTED}，调用异常返回 null（与 Fabric 侧一致）。
     */
    public static Result execute(ServerPlayer player, ServerLevel world, long trainId, Action action,
                                 long revision, String by, boolean force) {
        if (!available()) {
            return new Result(Status.UNSUPPORTED, "mtr.dispatch missing (need MTR 3.6.7+)");
        }
        try {
            Class<?> actionClass = find("mtr.dispatch.TrainDispatchAction");
            Class<?> serviceClass = find("mtr.dispatch.TrainDispatchService");
            if (actionClass == null || serviceClass == null) {
                return new Result(Status.UNSUPPORTED, "mtr.dispatch missing (need MTR 3.6.7+)");
            }
            Object act = null;
            for (Object candidate : actionClass.getEnumConstants()) {
                if (candidate instanceof Enum<?> e && e.name().equals(action.name())) {
                    act = candidate;
                    break;
                }
            }
            if (act == null) {
                act = actionClass.getEnumConstants()[0];
            }
            Method execute = serviceClass.getMethod("execute", ServerPlayer.class, ServerLevel.class,
                    long.class, actionClass, long.class, String.class, boolean.class);
            Object result = execute.invoke(null, player, world, trainId, act, revision, by, force);
            if (result == null) {
                return null;
            }
            Object okObj = result.getClass().getMethod("ok").invoke(result);
            Object statusObj = result.getClass().getMethod("status").invoke(result);
            Object detailObj = result.getClass().getMethod("detail").invoke(result);
            String statusName = String.valueOf(statusObj);
            Status status;
            if ("OK".equals(statusName)) {
                status = Status.OK;
            } else if ("RATE_LIMITED".equals(statusName)) {
                status = Status.RATE_LIMITED;
            } else if ("SERVER_ERROR".equals(statusName)) {
                status = Status.SERVER_ERROR;
            } else {
                status = Status.OTHER;
            }
            if (Boolean.TRUE.equals(okObj)) {
                status = Status.OK;
            }
            return new Result(status, detailObj == null ? "" : String.valueOf(detailObj));
        } catch (Throwable t) {
            return null;
        }
    }

    /** {@code Siding#getTrains()}（MTR 3.6.7）；3.6.6.1 退回反射私有字段 {@code trains}。 */
    public static List<TrainServer> trainsOf(Siding siding) {
        if (siding == null) {
            return Collections.emptyList();
        }
        Object raw = null;
        try {
            Method getter = siding.getClass().getMethod("getTrains");
            raw = getter.invoke(siding);
        } catch (Throwable ignored) {
        }
        if (raw == null) {
            try {
                Field field = Siding.class.getDeclaredField("trains");
                field.setAccessible(true);
                raw = field.get(siding);
            } catch (Throwable ignored) {
            }
        }
        if (raw instanceof Collection<?> collection) {
            List<TrainServer> out = new ArrayList<>();
            for (Object item : collection) {
                if (item instanceof TrainServer train) {
                    out.add(train);
                }
            }
            return out;
        }
        return Collections.emptyList();
    }

    /** {@code TrainServer#getRouteId()}（MTR 3.6.7）；3.6.6.1 退回反射私有字段 {@code routeId}。 */
    public static long routeIdOf(TrainServer train) {
        if (train == null) {
            return 0L;
        }
        try {
            Method getter = train.getClass().getMethod("getRouteId");
            Object raw = getter.invoke(train);
            if (raw instanceof Number number) {
                return number.longValue();
            }
        } catch (Throwable ignored) {
        }
        try {
            Field field = TrainServer.class.getDeclaredField("routeId");
            field.setAccessible(true);
            Object raw = field.get(train);
            if (raw instanceof Number number) {
                return number.longValue();
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }
}
