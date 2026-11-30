// PSL 控制面板：选择站台 + 隔离/复位 + 开/关整个站台的门；复位时开关门锁定。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * PSL 的控制面板。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslScreen.java} 一一对应）：
 * {@code Screen} → {@link Screen}（{@code textRenderer} → {@code font}，
 * {@code DrawContext} → {@link GuiGraphics}，{@code close()} → {@link #onClose}），
 * {@code ButtonWidget.builder(...).dimensions(...)} → {@link Button#builder}{@code .bounds(...)}，
 * {@code ClientPlayNetworking.send} → {@link Net#sendToServer}。
 *
 * <p><b>按钮互斥灰化（与 Fabric 同语义）</b>：复位时「开门 / 关门」都灰；
 * 隔离时按面板里最后一次下发的门状态灰掉对立的那一个 —— 开门已开 → 开门灰，
 * 关门已关 → 关门灰，两个不可能同时点亮。
 */
public final class PslScreen extends Screen {

    private final BlockPos pos;
    private boolean isolated;
    private long platformId;
    /** 面板里最后一次下发的门状态：true=开，false=关。 */
    private Boolean openState;
    private final long[] platformIds;
    private final String[] platformNames;

    private Button platformButton;
    private Button isolateButton;
    private Button openButton;
    private Button closeButton;

    public PslScreen(final BlockPos pos, final boolean isolated, final long platformId,
                     final boolean desiredOpen, final long[] platformIds, final String[] platformNames) {
        super(Component.literal("屏蔽门控制面板"));
        this.pos = pos;
        this.isolated = isolated;
        this.platformId = platformId;
        this.openState = desiredOpen ? Boolean.TRUE : Boolean.FALSE;
        this.platformIds = platformIds;
        this.platformNames = platformNames;
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 110;
        int y = this.height / 2 - 60;

        // 选择站台（自动识别不到时就靠这个）
        this.platformButton = Button.builder(platformLabel(), b ->
                this.minecraft.setScreen(new PslPlatformScreen(this, this.platformIds, this.platformNames,
                        id -> {
                            this.platformId = id;
                            sendSetPlatform(id);
                        }))).bounds(left, y, 220, 20).build();
        this.addRenderableWidget(this.platformButton);
        y += 28;

        this.isolateButton = Button.builder(isolateLabel(), b -> {
            this.isolated = !this.isolated;
            send(PslNet.ACTION_TOGGLE_ISOLATE);
            refresh();
        }).bounds(left, y, 220, 20).build();
        this.addRenderableWidget(this.isolateButton);
        y += 28;

        this.openButton = Button.builder(Component.literal("开门"), b -> {
            send(PslNet.ACTION_OPEN);
            this.openState = Boolean.TRUE;
            refresh();
        }).bounds(left, y, 108, 20).build();
        this.addRenderableWidget(this.openButton);

        this.closeButton = Button.builder(Component.literal("关门"), b -> {
            send(PslNet.ACTION_CLOSE);
            this.openState = Boolean.FALSE;
            refresh();
        }).bounds(left + 112, y, 108, 20).build();
        this.addRenderableWidget(this.closeButton);
        y += 32;

        this.addRenderableWidget(Button.builder(Component.literal("关闭"), b -> this.onClose())
                .bounds(left, y, 220, 20).build());

        refresh();
    }

    private Component platformLabel() {
        if (this.platformId == 0L) {
            return Component.literal("选择站台：未绑定");
        }
        for (int i = 0; i < this.platformIds.length; i++) {
            if (this.platformIds[i] == this.platformId) {
                final String name = this.platformNames[i];
                return Component.literal("选择站台：" + (name == null || name.isEmpty()
                        ? "#" + this.platformId : name));
            }
        }
        return Component.literal("选择站台：#" + this.platformId);
    }

    private Component isolateLabel() {
        return Component.literal("总开关：" + (this.isolated ? "隔离（门跟面板按钮走）" : "复位（门跟列车走）"));
    }

    private void refresh() {
        if (this.platformButton != null) {
            this.platformButton.setMessage(platformLabel());
        }
        if (this.isolateButton != null) {
            this.isolateButton.setMessage(isolateLabel());
        }
        final boolean active = this.isolated;
        // 复位时两个都锁；隔离时按当前门状态灰掉对立的那一个
        if (this.openButton != null) {
            this.openButton.active = active && !Boolean.TRUE.equals(this.openState);
        }
        if (this.closeButton != null) {
            this.closeButton.active = active && !Boolean.FALSE.equals(this.openState);
        }
    }

    private void send(final int action) {
        final FriendlyByteBuf buf = Net.buf();
        buf.writeBlockPos(this.pos);
        buf.writeVarInt(action);
        Net.sendToServer(PslNet.CHANNEL_ACTION, buf);
    }

    private void sendSetPlatform(final long id) {
        final FriendlyByteBuf buf = Net.buf();
        buf.writeBlockPos(this.pos);
        buf.writeLong(id);
        Net.sendToServer(PslNet.CHANNEL_SET_PLATFORM, buf);
    }

    @Override
    public void render(final GuiGraphics context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredString(this.font, this.title, this.width / 2,
                this.height / 2 - 84, 0xFFFFFF);
        if (this.platformId == 0L) {
            context.drawCenteredString(this.font,
                    Component.literal("这块 PSL 没绑定站台：点上面那行选一个"),
                    this.width / 2, this.height / 2 - 72, 0xFF8888);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
