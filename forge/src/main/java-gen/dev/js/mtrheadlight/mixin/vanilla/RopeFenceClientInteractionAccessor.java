package dev.js.mtrheadlight.mixin.vanilla;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({MultiPlayerGameMode.class})
public interface RopeFenceClientInteractionAccessor {
   @Invoker("sendSequencedPacket")
   void mtrlte$sendSequencedPacket(ClientLevel var1, PredictiveAction var2);
}
