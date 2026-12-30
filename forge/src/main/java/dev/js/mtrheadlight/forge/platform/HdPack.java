package dev.js.mtrheadlight.forge.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.resource.PathPackResources;

public final class HdPack {
    private HdPack() {}

    public static void add(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        var root = ModList.get().getModFileById(Reg.MOD_ID).getFile().findResource("resourcepacks", "lted_hd");
        event.addRepositorySource(consumer -> {
            Pack pack = Pack.readMetaAndCreate("mtrlte:lted_hd", Component.translatable("pack.mtrlte.lted_hd"),
                    false, id -> new PathPackResources(id, true, root), PackType.CLIENT_RESOURCES,
                    Pack.Position.TOP, PackSource.BUILT_IN);
            if (pack != null) consumer.accept(pack);
        });
    }
}
