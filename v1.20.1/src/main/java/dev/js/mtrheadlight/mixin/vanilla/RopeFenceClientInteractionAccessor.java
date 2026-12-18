// 给 RopeFenceUnbindClientMixin 调原版私有的 ClientPlayerInteractionManager#sendSequencedPacket。
package dev.js.mtrheadlight.mixin.vanilla;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.SequencedPacketCreator;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientPlayerInteractionManager.class)
public interface RopeFenceClientInteractionAccessor {

    @Invoker("sendSequencedPacket")
    void mtrlte$sendSequencedPacket(ClientWorld world, SequencedPacketCreator packetCreator);
}
