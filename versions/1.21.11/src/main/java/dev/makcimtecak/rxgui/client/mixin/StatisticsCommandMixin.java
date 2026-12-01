package dev.makcimtecak.rxgui.client.mixin;

import dev.makcimtecak.rxgui.client.feature.StaffStatisticsRuntime;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.screen.Screen;

/** Fabric covers typed commands. Click commands have a separate unsigned send path. */
@Mixin(ClientPlayNetworkHandler.class)
abstract class StatisticsCommandMixin {
    @Inject(method = "runClickEventCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayNetworkHandler;sendPacket(Lnet/minecraft/network/packet/Packet;)V", shift = At.Shift.AFTER))
    private void rxstaff$sentUnsignedCommand(String command, Screen screen, CallbackInfo result) {
        StaffStatisticsRuntime.outgoingCommand(command);
    }
}
