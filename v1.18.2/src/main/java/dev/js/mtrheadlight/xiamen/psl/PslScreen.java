// PSL 控制面板：选择站台 + 隔离/复位 + 开/关整个站台的门；复位时开关门锁定。
package dev.js.mtrheadlight.xiamen.psl;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** PSL 的控制面板。 */
public final class PslScreen extends Screen {

    private final BlockPos pos;
    private boolean isolated;
    private long platformId;
    /** 面板里最后一次下发的门状态：true=开，false=关，null=还没操作过。 */
    private Boolean openState;
    private final long[] platformIds;
    private final String[] platformNames;

    private ButtonWidget platformButton;
    private ButtonWidget isolateButton;
    private ButtonWidget openButton;
    private ButtonWidget closeButton;

    public PslScreen(final BlockPos pos, final boolean isolated, final long platformId,
                     final boolean desiredOpen, final long[] platformIds,
                     final String[] platformNames) {
        super(new net.minecraft.text.LiteralText("屏蔽门控制面板"));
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
        this.platformButton = dev.js.mtrheadlight.compat.Buttons.builder(platformLabel(), b ->
                this.client.setScreen(new PslPlatformScreen(this, this.platformIds, this.platformNames,
                        id -> {
                            this.platformId = id;
                            sendSetPlatform(id);
                        }))).dimensions(left, y, 220, 20).build();
        this.addDrawableChild(this.platformButton);
        y += 28;

        this.isolateButton = dev.js.mtrheadlight.compat.Buttons.builder(isolateLabel(), b -> {
            this.isolated = !this.isolated;
            send(PslNet.ACTION_TOGGLE_ISOLATE);
            refresh();
        }).dimensions(left, y, 220, 20).build();
        this.addDrawableChild(this.isolateButton);
        y += 28;

        this.openButton = dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("开门"), b -> {
            send(PslNet.ACTION_OPEN);
            this.openState = Boolean.TRUE;
            refresh();
        }).dimensions(left, y, 108, 20).build();
        this.addDrawableChild(this.openButton);

        this.closeButton = dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("关门"), b -> {
            send(PslNet.ACTION_CLOSE);
            this.openState = Boolean.FALSE;
            refresh();
        }).dimensions(left + 112, y, 108, 20).build();
        this.addDrawableChild(this.closeButton);
        y += 32;

        this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("关闭"), b -> this.close())
                .dimensions(left, y, 220, 20).build());

        refresh();
    }

    private Text platformLabel() {
        if (this.platformId == 0L) {
            return new net.minecraft.text.LiteralText("选择站台：未绑定");
        }
        for (int i = 0; i < this.platformIds.length; i++) {
            if (this.platformIds[i] == this.platformId) {
                final String name = this.platformNames[i];
                return new net.minecraft.text.LiteralText("选择站台：" + (name == null || name.isEmpty()
                        ? "#" + this.platformId : name));
            }
        }
        return new net.minecraft.text.LiteralText("选择站台：#" + this.platformId);
    }

    private Text isolateLabel() {
        return new net.minecraft.text.LiteralText("总开关：" + (this.isolated ? "隔离（门跟面板按钮走）" : "复位（门跟列车走）"));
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
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(this.pos);
        buf.writeVarInt(action);
        ClientPlayNetworking.send(PslNet.CHANNEL_ACTION, buf);
    }

    private void sendSetPlatform(final long id) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(this.pos);
        buf.writeLong(id);
        ClientPlayNetworking.send(PslNet.CHANNEL_SET_PLATFORM, buf);
    }

    @Override
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(matrices);
        centered(matrices, this.title, this.height / 2 - 84, 0xFFFFFF);
        if (this.platformId == 0L) {
            centered(matrices, new net.minecraft.text.LiteralText("这块 PSL 没绑定站台：点上面那行选一个"),
                    this.height / 2 - 72, 0xFF8888);
        }
        super.render(matrices, mouseX, mouseY, delta);
    }

    /** 1.19.4 的 TextRenderer 还没有 {@code drawCenteredTextWithShadow}（1.20 才加），手动对中。 */
    private void centered(final MatrixStack matrices, final Text text, final int y, final int color) {
        this.textRenderer.drawWithShadow(matrices, text,
                (this.width - this.textRenderer.getWidth(text)) / 2.0F, y, color);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
