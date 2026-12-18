// 紧急停车提示的客户端：收 mtrlte:esb_alert，屏幕居中、物品栏上方持续显示红色提示。
// 单独成类：XiamenEsbObjects 会被服务端入口引用，它自己不能引用任何 client 类。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.LinkedHashMap;
import java.util.Map;

/** 紧急停车红色提示（HUD，action bar 上方逐行堆叠）。 */
public final class XiamenEsbClient {

    /** 提示颜色：红（ARGB，不透明）。 */
    private static final int COLOR = 0xFF5555;

    /** 恢复提示颜色：绿。 */
    private static final int COLOR_RECOVERED = 0xFF55FF55;

    /** 「已恢复运行」停留时间（毫秒）。 */
    private static final long RECOVERED_MILLIS = 5000L;

    /** 恢复提示消失的时刻（0 = 不显示）。 */
    private static long recoveredUntil;

    /** 物品栏上方（action bar 位置）的基准 Y；多条提示从这里逐行向上堆。 */
    private static final int BASE_Y_OFFSET = 59;

    /** 行高。 */
    private static final int LINE_HEIGHT = 12;

    /** 当前激活中的提示（platformId → 文本）。只在客户端主线程读写。 */
    private static final Map<Long, String> ALERTS = new LinkedHashMap<>();

    private static boolean clientRegistered;

    private XiamenEsbClient() {
    }

    public static void register() {
        if (clientRegistered) {
            return;
        }
        clientRegistered = true;

        try {
            ClientPlayNetworking.registerGlobalReceiver(XiamenEsbNet.CHANNEL,
                    (client, handler, buf, sender) -> {
                        final byte kind = buf.readByte();
                        final long platformId;
                        final String text;
                        final long[] ids;
                        final String[] texts;
                        if (kind == XiamenEsbNet.KIND_SET) {
                            platformId = buf.readLong();
                            text = buf.readString(32767);
                            ids = null;
                            texts = null;
                        } else if (kind == XiamenEsbNet.KIND_CLEAR) {
                            platformId = buf.readLong();
                            text = null;
                            ids = null;
                            texts = null;
                        } else if (kind == XiamenEsbNet.KIND_SYNC) {
                            final int count = buf.readVarInt();
                            ids = new long[count];
                            texts = new String[count];
                            for (int i = 0; i < count; i++) {
                                ids[i] = buf.readLong();
                                texts[i] = buf.readString(32767);
                            }
                            platformId = 0L;
                            text = null;
                        } else {
                            return;
                        }
                        client.execute(() -> apply(kind, platformId, text, ids, texts));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] esb alert channel unavailable on the client", t);
        }

        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
                ALERTS.clear();
                recoveredUntil = 0L;
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] esb alert disconnect hook unavailable", t);
        }

        try {
            HudRenderCallback.EVENT.register(XiamenEsbClient::render);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] esb alert hud renderer unavailable", t);
        }

        try {
            // 换存档后客户端残留的旧提示别带进新世界。
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (client.world == null && (!ALERTS.isEmpty() || recoveredUntil != 0L)) {
                    ALERTS.clear();
                    recoveredUntil = 0L;
                }
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] esb alert tick hook unavailable", t);
        }
    }

    private static void apply(final byte kind, final long platformId, final String text,
                              final long[] ids, final String[] texts) {
        final Long key = Long.valueOf(platformId);
        if (kind == XiamenEsbNet.KIND_SET) {
            ALERTS.put(key, text == null ? "" : text);
        } else if (kind == XiamenEsbNet.KIND_CLEAR) {
            ALERTS.remove(key);
            recoveredUntil = System.currentTimeMillis() + RECOVERED_MILLIS;
        } else if (kind == XiamenEsbNet.KIND_SYNC) {
            ALERTS.clear();
            recoveredUntil = 0L;
            if (ids != null && texts != null) {
                for (int i = 0; i < ids.length && i < texts.length; i++) {
                    ALERTS.put(Long.valueOf(ids[i]), texts[i] == null ? "" : texts[i]);
                }
            }
        }
    }

    private static void render(final DrawContext context, final float tickDelta) {
        final boolean recovered = recoveredUntil != 0L && System.currentTimeMillis() < recoveredUntil;
        if (ALERTS.isEmpty() && !recovered) {
            return;
        }
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.options.hudHidden) {
            return;
        }
        final TextRenderer textRenderer = client.textRenderer;
        final int centerX = context.getScaledWindowWidth() / 2;
        // 物品栏上方（action bar 位置）：多条从下往上堆
        int y = context.getScaledWindowHeight() - BASE_Y_OFFSET;
        for (final String line : ALERTS.values()) {
            if (line != null && !line.isEmpty()) {
                context.drawCenteredTextWithShadow(textRenderer, Text.literal(line), centerX, y, COLOR);
            }
            y -= LINE_HEIGHT;
        }
        if (recovered) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("已恢复运行"), centerX, y, COLOR_RECOVERED);
        }
    }
}
