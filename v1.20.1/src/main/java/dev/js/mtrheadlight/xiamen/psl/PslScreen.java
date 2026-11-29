// PSL 控制面板：隔离/复位 + 开/关整个站台的门；复位时开关门锁定。
package dev.js.mtrheadlight.xiamen.psl;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** PSL 的控制面板。 */
public final class PslScreen extends Screen {

    private final BlockPos pos;
    private boolean isolated;
    private final long platformId;

    private ButtonWidget isolateButton;
    private ButtonWidget openButton;
    private ButtonWidget closeButton;

    public PslScreen(final BlockPos pos, final boolean isolated, final long platformId) {
        super(Text.literal("屏蔽门控制面板"));
        this.pos = pos;
        this.isolated = isolated;
        this.platformId = platformId;
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 110;
        int y = this.height / 2 - 40;

        this.isolateButton = ButtonWidget.builder(isolateLabel(), b -> {
            this.isolated = !this.isolated;
            send(PslNet.ACTION_TOGGLE_ISOLATE);
            refresh();
        }).dimensions(left, y, 220, 20).build();
        this.addDrawableChild(this.isolateButton);
        y += 28;

        this.openButton = ButtonWidget.builder(Text.literal("开门"), b -> {
            send(PslNet.ACTION_OPEN);
            this.close();
        }).dimensions(left, y, 108, 20).build();
        this.addDrawableChild(this.openButton);

        this.closeButton = ButtonWidget.builder(Text.literal("关门"), b -> {
            send(PslNet.ACTION_CLOSE);
            this.close();
        }).dimensions(left + 112, y, 108, 20).build();
        this.addDrawableChild(this.closeButton);
        y += 32;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                .dimensions(left, y, 220, 20).build());

        refresh();
    }

    private Text isolateLabel() {
        return Text.literal("总开关：" + (this.isolated ? "隔离（门跟面板按钮走）" : "复位（门跟列车走）"));
    }

    private void refresh() {
        if (this.isolateButton != null) {
            this.isolateButton.setMessage(isolateLabel());
        }
        // 复位状态：门由列车控制，开关按钮锁定
        final boolean active = this.isolated;
        if (this.openButton != null) {
            this.openButton.active = active;
        }
        if (this.closeButton != null) {
            this.closeButton.active = active;
        }
    }

    private void send(final int action) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(this.pos);
        buf.writeVarInt(action);
        ClientPlayNetworking.send(PslNet.CHANNEL_ACTION, buf);
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2,
                this.height / 2 - 70, 0xFFFFFF);
        if (this.platformId == 0L) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("这块 PSL 没绑上站台（放在站台旁边再试着放一次）"),
                    this.width / 2, this.height / 2 - 56, 0xFF8888);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
