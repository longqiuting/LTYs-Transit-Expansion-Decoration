package dev.js.mtrheadlight.machine;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ui.LtedUi;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import java.util.UUID;

/** Shared confirmation screen for balance enquiries, card services and ticket disposal. */
final class FareScreen extends Screen {
    private final UUID id;
    private final Text detail, balance;
    private final Text[] rows;
    private int selected = -1;
    private int top, panelHeight;
    private ButtonWidget confirm;
    private boolean sent;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FareService.CHANNEL, (client, handler, buf, responseSender) -> {
            UUID id = buf.readUuid();
            Text title = buf.readText(), detail = buf.readText();
            int balance = buf.readInt(), count = buf.readVarInt();
            if (count < 1 || count > 6) return;
            Text[] rows = new Text[count];
            for (int i = 0; i < count; i++) rows[i] = buf.readText();
            client.execute(() -> client.setScreen(new FareScreen(id, title, detail, balance, rows)));
        });
    }
    private FareScreen(UUID id, Text title, Text detail, int balance, Text[] rows) {
        super(title);
        this.id = id;
        this.detail = detail;
        this.balance = FareService.label("wallet", balance);
        this.rows = rows;
    }
    @Override protected void init() {
        int left = width / 2 - 137;
        int step = Math.min(22, (height - 97) / rows.length);
        panelHeight = 91 + step * rows.length;
        top = (height - panelHeight) / 2;
        for (int i = 0; i < rows.length; i++) {
            int row = i;
            addDrawableChild(LtedButton.of(rows[i], button -> {
                selected = row;
                confirm.active = true;
            }).dimensions(left, top + 55 + step * i, 274, step - 2).build());
        }
        int y = top + panelHeight - 28;
        addDrawableChild(LtedButton.of(FareService.label("cancel"), b -> close()).dimensions(left, y, 85, 20).build());
        confirm = addDrawableChild(LtedButton.of(FareService.label("confirm"), b -> submit())
                .dimensions(left + 91, y, 183, 20).build());
        confirm.active = selected >= 0;
    }
    private void submit() {
        if (sent || selected < 0) return;
        sent = true;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(id);
        buf.writeVarInt(selected);
        ClientPlayNetworking.send(FareService.CHANNEL, buf);
        close();
    }
    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        LtedUi.overlay(ctx, width, height);
        int x = width / 2;
        LtedUi.panel(ctx, x - 147, top, 294, panelHeight);
        ctx.drawCenteredTextWithShadow(textRenderer, title, x, top + 9, 0xffffff);
        ctx.drawCenteredTextWithShadow(textRenderer, balance, x, top + 24, 0x77dbcb);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(detail.getString(), 274)), x, top + 38, 0xdddddd);
        super.render(ctx, mouseX, mouseY, delta);
        if (selected >= 0) {
            int y = top + 55 + selected * ((panelHeight - 91) / rows.length);
            ctx.drawBorder(x - 138, y - 1, 276, (panelHeight - 91) / rows.length, 0xff4ce5cf);
        }
    }
    @Override public boolean shouldPause() { return false; }
}

