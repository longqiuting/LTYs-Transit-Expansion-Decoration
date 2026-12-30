package dev.js.mtrheadlight.machine;

import com.google.gson.Gson;
import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import dev.js.mtrheadlight.xiamen.machine.FangsuTicketUi;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fangsu registers the catalogue before worlds load. Item suppliers are only ready at tab build time. */
public final class CityTickets {
    static final String V2 = "com.fangsu.ticketSystem.v2.";
    private static final String PRESET = "/assets/mtrlte/ticketing/presets/lted_cities.json";
    private static final Map<String, List<String>> PRODUCTS = new LinkedHashMap<>();
    private static final java.util.Set<String> CARDS = new java.util.LinkedHashSet<>();

    // Use the catalogue as the single source of truth for both shop and creative order.
    private static void index(String json) {
        PRODUCTS.clear();
        CARDS.clear();
        for (var entry : com.google.gson.JsonParser.parseString(json).getAsJsonObject()
                .getAsJsonObject("products").entrySet()) {
            String id=entry.getKey();
            String city=id.substring(id.indexOf(':')+1,id.indexOf('_'));
            PRODUCTS.computeIfAbsent(city,k -> new java.util.ArrayList<>()).add(id);
            String kind=entry.getValue().getAsJsonObject().get("kind").getAsString();
            if (kind.equals("DAY") || kind.equals("IC")) CARDS.add(id);
        }
        PRODUCTS.put("fangsu",List.of("fangsu:single"));
        CARDS.add("fangsu:ic");
        CARDS.add("fangsu:day");
    }
    private static final java.util.Set<String> CARD_VIEW = java.util.Collections.unmodifiableSet(CARDS);
    static java.util.Set<String> cards() { return CARD_VIEW; }
    private static final Class<?> REGISTRY = findRegistry();
    private CityTickets() {}

    static List<String> products(String city) { return PRODUCTS.getOrDefault(city, List.of()); }
    public static boolean usesV2() { return REGISTRY != null; }
    private static Class<?> findRegistry() {
        if (!FangsuTicketUi.loaded()) return null;
        try { return Class.forName(V2 + "TicketCatalogueRegistry", false, CityTickets.class.getClassLoader()); }
        catch (ClassNotFoundException legacy) { return null; }
    }

    static void register() {
        if (!usesV2()) return;
        try (var stream = CityTickets.class.getResourceAsStream(PRESET)) {
            if (stream == null) throw new IOException("Missing " + PRESET);
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            REGISTRY.getMethod("register", String.class).invoke(null, json);
            index(json);
            LteLog.LOGGER.info("[lte] Registered city tickets with Fangsu v2");
            tab(json);
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            LteLog.LOGGER.warn("[lte] Failed to register Fangsu city tickets", e);
        }
    }

    private static void tab(String json) {
        var tabId = new Identifier("mtrlte", "tickets");
        var icon = Registry.register(Registries.ITEM, new Identifier("mtrlte", "tab_tickets"), new Item(new Item.Settings()));
        Registry.register(Registries.ITEM_GROUP, tabId, FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.mtrlte.tickets"))
                .icon(() -> new ItemStack(icon)).build());
        Map<String, ItemStack> templates = new LinkedHashMap<>();
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, tabId))
                .register(entries -> {
                    if (templates.isEmpty()) {
                        try { issue(templates, json); }
                        catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                            templates.clear();
                            LteLog.LOGGER.warn("[lte] Cannot issue creative tickets", e);
                        }
                    }
                    for (ItemStack stack : templates.values()) entries.add(stack.copy());
                });
    }

    // Creative tabs can be built outside a world. Never read or mutate server data here.
    private static void issue(Map<String, ItemStack> templates, String json) throws ReflectiveOperationException {
        Class<?> catalogueType = Class.forName(V2 + "TicketDefinitions$Catalogue");
        Class<?> productType = Class.forName(V2 + "TicketDefinitions$Product");
        Gson gson = (Gson) Class.forName(V2 + "TicketDefinitions").getField("JSON").get(null);
        Object catalogue = gson.fromJson(json, catalogueType);
        Map<?, ?> all = (Map<?, ?>) catalogueType.getField("products").get(catalogue);
        Method issue = Class.forName(V2 + "TicketCards").getMethod("issue", productType, int.class, catalogueType);
        for (String id : PRODUCTS.values().stream().flatMap(List::stream).filter(all::containsKey).toList()) {
            Object product = all.get(id);
            productType.getField("id").set(product, id);
            int price = productType.getField("price").getInt(product);
            ItemStack stack = (ItemStack) issue.invoke(null, product, price, catalogue);
            if (stack.isEmpty() || stack.getCount() != 1 || !stack.hasNbt() || !stack.getNbt().contains("FangsuTicket"))
                throw new IllegalStateException("Invalid Fangsu ticket " + id);
            templates.put(id, stack);
        }
    }
}
