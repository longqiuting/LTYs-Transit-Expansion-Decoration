package dev.js.mtrheadlight.security;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import dev.js.mtrheadlight.dashboard.DashboardCache;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Shared checklist for one checkpoint and the dashboard. No inventory slots or item transfers. */
public final class AirportScreen extends Screen {
    private static final int ROW = 20;
    private record Entry(Identifier id, String name, String query) {}
    private final Screen parent;
    private final Consumer<AirportRules> save;
    private final Set<Identifier> selected;
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> filtered = new ArrayList<>();
    private TextFieldWidget search;
    private int left, top, span, rows, offset;
    private boolean onlyChecked;
    private boolean limitReached;

    public AirportScreen(Screen parent, AirportRules rules, Consumer<AirportRules> save) {
        super(Text.translatable(parent == null ? "screen.mtrlte.airport.local" : "screen.mtrlte.airport.global"));
        this.parent = parent;
        this.save = save;
        selected = new HashSet<>(rules.ids());
        for (Identifier id : Registries.ITEM.getIds()) {
            if (Registries.ITEM.get(id) == Items.AIR || id.toString().length() > AirportRules.ID_LENGTH) continue;
            String name;
            try {
                name = Registries.ITEM.get(id).getName().getString();
            } catch (RuntimeException unavailable) {
                name = id.toString();
            }
            all.add(new Entry(id, name, name.toLowerCase(Locale.ROOT) + " " + id));
        }
        selected.removeIf(id -> !Registries.ITEM.containsId(id) || Registries.ITEM.get(id) == Items.AIR);
        all.sort(Comparator.comparing((Entry e) -> !selected.contains(e.id()))
                .thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(e -> e.id().toString()));
    }

    @Override protected void init() {
        span = Math.min(410, width - 32);
        left = (width - span) / 2;
        rows = Math.max(1, Math.min(17, (height - 110) / ROW));
        top = (height - rows * ROW) / 2;
        String query = search == null ? "" : search.getText();
        search = new LtedField(textRenderer, left, top - 26, span - 90, 18, tr("search"));
        search.setMaxLength(AirportRules.ID_LENGTH);
        search.setPlaceholder(tr("search"));
        search.setText(query);
        search.setChangedListener(value -> refresh());
        addDrawableChild(search);
        addDrawableChild(LtedButton.of(filterLabel(), button -> {
            onlyChecked = !onlyChecked;
            button.setMessage(filterLabel());
            refresh();
        }).dimensions(left + span - 84, top - 27, 84, 20).build());
        int w = (span - 8) / 3;
        button(0, w, tr("reset"), () -> {
            selected.clear();
            selected.addAll(AirportRules.DEFAULT.ids());
            refresh();
        });
        button(1, w, tr("clear"), () -> { selected.clear(); refresh(); });
        button(2, w, Text.translatable("gui.cancel"), () -> client.setScreen(parent));
        refresh();
    }

    private static Text tr(String key, Object... args) {
        return Text.translatable("screen.mtrlte.airport." + key, args);
    }

    private Text filterLabel() { return tr(onlyChecked ? "all" : "checked"); }

    private void button(int i, int w, Text label, Runnable action) {
        addDrawableChild(LtedButton.of(label, button -> action.run())
                .dimensions(left + (w + 4) * i, top + rows * ROW + 19, w, 20).build());
    }

    private void refresh() {
        offset = 0;
        limitReached = false;
        filter(search.getText());
    }

    private void filter(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (Entry e : all) {
            if ((!onlyChecked || selected.contains(e.id())) && e.query().contains(q)) filtered.add(e);
        }
    }

    private int rowAt(double x, double y) {
        if (x < left || x >= left + span || y < top || y >= top + rows * ROW) return -1;
        int index = offset + (int)(y - top) / ROW;
        return index < filtered.size() ? index : -1;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        int index = rowAt(x, y);
        if (index < 0 || button != 0) return super.mouseClicked(x, y, button);
        Identifier id = filtered.get(index).id();
        limitReached = false;
        if (selected.remove(id)) {
            if (onlyChecked) filtered.remove(index);
            offset = Math.min(offset, Math.max(0, filtered.size() - rows));
        } else if (selected.size() < AirportRules.LIMIT) selected.add(id);
        else limitReached = true;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (x < left || x >= left + span || y < top || y >= top + rows * ROW) return false;
        offset = Math.max(0, Math.min(filtered.size() - rows, offset - (int)Math.signum(delta) * 3));
        return true;
    }

    @Override public void tick() { search.tick(); }
    @Override public void close() { save.accept(new AirportRules(selected));client.setScreen(parent); }

    @Override public void render(DrawContext ctx, int mx, int my, float delta) {
        int bottom = top + rows * ROW;
        LtedUi.overlay(ctx,width,height);
        ctx.fill(left - 10, top - 50, left + span + 10, bottom + 47, LtedUi.ARGB_BACKGROUND);
        ctx.drawBorder(left - 10, top - 50, span + 20, bottom - top + 97, LtedUi.ARGB_GRAY);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 43, 0xFFFFFF);
        super.render(ctx, mx, my, delta);
        int hover = rowAt(mx, my);
        for (int i = offset; i < Math.min(offset + rows, filtered.size()); i++) {
            Entry e = filtered.get(i);
            int y = top + (i - offset) * ROW;
            boolean checked = selected.contains(e.id());
            if (i == hover) ctx.fill(left, y, left + span, y + ROW, 0x30FFFFFF);
            ctx.drawBorder(left + 2, y + 5, 10, 10, LtedUi.ARGB_LIGHT_GRAY);
            if (checked) ctx.fill(left + 4, y + 7, left + 10, y + 13, LtedUi.FOCUS);
            ctx.drawItem(new ItemStack(Registries.ITEM.get(e.id())), left + 18, y + 2);
            ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(e.name(), span - 48), left + 40, y + 6,
                    checked ? 0xB8E7FF : 0xDDDDDD);
        }
        if (filtered.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, tr("empty"), width / 2, top + 6, 0xAAAAAA);
        if (filtered.size() > rows) {
            int h = Math.max(6, (bottom - top) * rows / filtered.size());
            int start = top + (bottom - top - h) * offset / (filtered.size() - rows);
            ctx.fill(left + span - 3, start, left + span, start + h, LtedUi.ARGB_LIGHT_GRAY);
        }
        boolean covered = parent == null && DashboardCache.live().airportOverride();
        Text hint = limitReached ? tr("limit", AirportRules.LIMIT) : tr(covered ? "covered" : "hint", selected.size());
        ctx.drawCenteredTextWithShadow(textRenderer, hint, width / 2, bottom + 5,
                covered || limitReached ? 0xFFD288 : 0xBBBBBB);
        if (hover >= 0) ctx.drawTooltip(textRenderer, Text.literal(filtered.get(hover).id().toString()), mx, my);
    }
}
