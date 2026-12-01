package dev.makcimtecak.rxgui.client.mixin;

import dev.makcimtecak.rxgui.client.feature.StaffStatisticsRuntime;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabric's COMMAND event handles signed commands; this covers the unsigned path. */
@Mixin(ClientPlayNetworkHandler.class)
abstract class StatisticsCommandMixin {
    @Inject(method = "sendCommand", at = @At("RETURN"))
    private void rxstaff$sentUnsignedCommand(String command, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ()) StaffStatisticsRuntime.outgoingCommand(command);
    }
}
