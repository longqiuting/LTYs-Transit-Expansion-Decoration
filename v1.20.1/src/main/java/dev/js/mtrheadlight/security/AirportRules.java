package dev.js.mtrheadlight.security;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Immutable item IDs. A saved empty list deliberately allows all items. */
public record AirportRules(Set<Identifier> ids) {
    public static final int LIMIT = 128;
    public static final int ID_LENGTH = 192;
    public static final AirportRules DEFAULT = new AirportRules(Set.of(
            new Identifier("minecraft", "tnt"), new Identifier("minecraft", "gunpowder"),
            new Identifier("minecraft", "flint_and_steel"), new Identifier("minecraft", "lava_bucket"),
            new Identifier("minecraft", "end_crystal")));
    private static final String KEY = "AirportDangerousItems";

    public AirportRules {
        ids = Set.copyOf(ids);
        if (ids.size() > LIMIT || ids.stream().anyMatch(id -> id.toString().length() > ID_LENGTH)) {
            throw new IllegalArgumentException("Airport item list too large");
        }
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ids.contains(Registries.ITEM.getId(stack.getItem()));
    }

    ItemStack firstMatch(Inventory inventory) {
        if (!ids.isEmpty()) {
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.getStack(i);
                if (matches(stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    // Includes armor and offhand. Also check the 2x2 crafting inputs and the held cursor stack.
    ItemStack firstMatch(PlayerEntity player) {
        ItemStack found = firstMatch(player.getInventory());
        if (ids.isEmpty() || !found.isEmpty()) return found;
        for (int i = 1; i <= 4; i++) {
            ItemStack stack = player.playerScreenHandler.getSlot(i).getStack();
            if (matches(stack)) return stack;
        }
        ItemStack cursor = player.currentScreenHandler.getCursorStack();
        return matches(cursor) ? cursor : ItemStack.EMPTY;
    }

    public void writeNbt(NbtCompound tag) {
        NbtList list = new NbtList();
        for (Identifier id : ids) list.add(NbtString.of(id.toString()));
        tag.put(KEY, list);
    }

    public static AirportRules readNbt(NbtCompound tag) {
        if (tag == null || !tag.contains(KEY, NbtElement.LIST_TYPE)) return DEFAULT;
        NbtList list = tag.getList(KEY, NbtElement.STRING_TYPE);
        if (list.size() > LIMIT) return DEFAULT;
        Set<Identifier> items = new LinkedHashSet<>();
        for (int i = 0; i < list.size(); i++) {
            String key = list.getString(i);
            Identifier id = Identifier.tryParse(key);
            if (id == null || key.length() > ID_LENGTH) return DEFAULT;
            items.add(id);
        }
        return new AirportRules(items);
    }

    public void writeBuf(PacketByteBuf buf) {
        buf.writeVarInt(ids.size());
        for (Identifier id : ids) buf.writeString(id.toString(), ID_LENGTH);
    }

    public static AirportRules readBuf(PacketByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > LIMIT) throw new IllegalArgumentException("Invalid airport list size");
        Set<Identifier> ids = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            Identifier id = Identifier.tryParse(buf.readString(ID_LENGTH));
            if (id == null || !ids.add(id)) throw new IllegalArgumentException("Invalid airport item");
        }
        return new AirportRules(ids);
    }

    public boolean validItems() {
        return ids.stream().allMatch(id -> Registries.ITEM.containsId(id)
                && Registries.ITEM.get(id) != net.minecraft.item.Items.AIR);
    }
}
