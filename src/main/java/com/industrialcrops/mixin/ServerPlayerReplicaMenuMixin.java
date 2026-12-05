package com.industrialcrops.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.industrialcrops.replication.UniversalReplicaData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Keeps copied-machine menus synchronized and valid against their virtual state. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerReplicaMenuMixin {
    @Inject(
            method = "openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;",
            at = @At("RETURN")
    )
    private void industrialcrops$captureReplicaMenu(MenuProvider provider,
            Consumer<RegistryFriendlyByteBuf> extraDataWriter,
            CallbackInfoReturnable<OptionalInt> cir) {
        if (cir.getReturnValue().isPresent()) {
            ServerPlayer player = (ServerPlayer) (Object) this;
            UniversalReplicaData.registerActiveMenu(player.containerMenu);
        }
    }

    @WrapOperation(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V"
            )
    )
    private void industrialcrops$broadcastReplicaMenu(AbstractContainerMenu menu, Operation<Void> original) {
        if (!UniversalReplicaData.hasTrackedMenus()) {
            original.call(menu);
            return;
        }
        UniversalReplicaData.broadcastMenuChanges(menu, () -> original.call(menu));
    }

    // Keep the invocation available to other mods' Redirects (e.g. Deeper and Darker).
    @WrapOperation(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z"
            )
    )
    private boolean industrialcrops$validateReplicaMenu(AbstractContainerMenu menu, Player player,
            Operation<Boolean> original) {
        if (!UniversalReplicaData.hasTrackedMenus()) {
            return original.call(menu, player);
        }
        return UniversalReplicaData.checkMenuValidity(menu, player, () -> original.call(menu, player));
    }
}
