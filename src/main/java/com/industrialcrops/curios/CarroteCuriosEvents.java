package com.industrialcrops.curios;

import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.common.NeoForgeMod;
import java.util.ArrayList;

import static com.industrialcrops.curios.CarroteCuriosEffects.*;

public final class CarroteCuriosEvents {
    private static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));
    private static final ResourceLocation FLIGHT = ResourceLocation.fromNamespaceAndPath("carrote_curios", "flight");
    private static final ResourceLocation SWIFT_SPEED = ResourceLocation.fromNamespaceAndPath("carrote_curios", "swift_speed");
    private static final ResourceLocation SWIFT_STEP = ResourceLocation.fromNamespaceAndPath("carrote_curios", "swift_step");
    private static final ResourceLocation HASTE_ATTACK = ResourceLocation.fromNamespaceAndPath("carrote_curios", "haste_attack_speed");
    private static final ResourceLocation REACH_BLOCK = ResourceLocation.fromNamespaceAndPath("carrote_curios", "reach_block");
    private static final ResourceLocation REACH_ENTITY = ResourceLocation.fromNamespaceAndPath("carrote_curios", "reach_entity");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void incoming(LivingIncomingDamageEvent event) {
        if (event.getAmount() > 0 && event.getEntity() instanceof Player player) {
            boolean fireImmune = event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                    && has(player, CarroteCuriosItems.FIRE_PROTECTION);
            if (fireImmune
                    || (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) && has(player, CarroteCuriosItems.BLAST))
                    || (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL) && has(player, CarroteCuriosItems.FALL))
                    || blockAttack(player)) {
                if (fireImmune && player.isOnFire()) player.clearFire();
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        int hasteCount = count(event.getEntity(), CarroteCuriosItems.HASTE);
        if (hasteCount > 0 && event.getNewSpeed() > 0.0F) {
            event.setNewSpeed(event.getNewSpeed() * (1.0F + hasteCount));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (saveFromDeath(player)) event.setCanceled(true);
        else resetCarriedCharges(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void peacefulSpawns(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck event) {
        if (protectedSpawn(event, event.getSpawnType())) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void peacefulFinalize(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        if (protectedSpawn(event, event.getSpawnType())) event.setSpawnCancelled(true);
    }

    private static boolean protectedSpawn(net.neoforged.neoforge.event.entity.living.MobSpawnEvent event,
            net.minecraft.world.entity.MobSpawnType reason) {
        if (reason != net.minecraft.world.entity.MobSpawnType.NATURAL
                || event.getEntity().getType().getCategory() != net.minecraft.world.entity.MobCategory.MONSTER
                || event.getEntity().getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES)) return false;
        for (var player : event.getLevel().getLevel().players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(event.getX(), event.getY(), event.getZ()) <= 32 * 32
                    && has(player, CarroteCuriosItems.PEACE)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void villageLoot(net.neoforged.neoforge.event.LootTableLoadEvent event) {
        if (!event.getName().getNamespace().equals("minecraft") || !event.getName().getPath().startsWith("chests/village/")) return;
        var pool = net.minecraft.world.level.storage.loot.LootPool.lootPool().name("carrote_curios:village_carrote")
                .setRolls(net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(1))
                .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(0.25F));
        CarroteCuriosItems.ITEMS.getEntries().forEach(item -> pool.add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(item.get())));
        event.getTable().addPool(pool.build());
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 == 0) updateSubstituteCooldowns(player);
        var vision = player.getEffect(MobEffects.NIGHT_VISION);
        if ((vision == null || (!vision.isInfiniteDuration() && vision.getDuration() < 220))
                && has(player, CarroteCuriosItems.NIGHT_VISION)) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, true));
        }
        int luckCount = count(player, CarroteCuriosItems.LUCK);
        if (luckCount > 0) {
            int amplifier = 3 * luckCount - 1;
            var effect = player.getEffect(MobEffects.LUCK);
            if (effect == null || effect.getAmplifier() < amplifier
                    || (effect.getAmplifier() == amplifier && !effect.isInfiniteDuration() && effect.getDuration() < 10)) {
                player.addEffect(new MobEffectInstance(MobEffects.LUCK, 20, amplifier, true, false, true));
            }
        }
        boolean equipped = has(player, CarroteCuriosItems.FLIGHT);
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (equipped && !flight.hasModifier(FLIGHT)) {
            flight.addTransientModifier(new AttributeModifier(FLIGHT, 1D, AttributeModifier.Operation.ADD_VALUE));
        } else if (!equipped && flight.hasModifier(FLIGHT)) {
            flight.removeModifier(FLIGHT);
            if (!player.mayFly()) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
        if (player.isOnFire() && has(player, CarroteCuriosItems.FIRE_PROTECTION)) {
            player.clearFire();
        }
        int swiftCount = count(player, CarroteCuriosItems.SWIFT);
        syncModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SWIFT_SPEED,
                swiftCount > 0 ? 0.35D * swiftCount : 0.0D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        syncModifier(player.getAttribute(Attributes.STEP_HEIGHT), SWIFT_STEP,
                swiftCount > 0 ? 0.5D : 0.0D, AttributeModifier.Operation.ADD_VALUE);

        int hasteCount = count(player, CarroteCuriosItems.HASTE);
        syncModifier(player.getAttribute(Attributes.ATTACK_SPEED), HASTE_ATTACK,
                hasteCount > 0 ? 0.20D * hasteCount : 0.0D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        int reachCount = count(player, CarroteCuriosItems.REACH);
        syncModifier(player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE), REACH_BLOCK,
                reachCount > 0 ? 3.0D * reachCount : 0.0D, AttributeModifier.Operation.ADD_VALUE);
        syncModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), REACH_ENTITY,
                reachCount > 0 ? 2.0D * reachCount : 0.0D, AttributeModifier.Operation.ADD_VALUE);

        if ((player.tickCount & 1) == 0 && player.isAlive() && !player.isSpectator() && !player.isShiftKeyDown()) {
            int magnetCount = count(player, CarroteCuriosItems.MAGNET);
            if (magnetCount > 0) {
                pullNearbyDrops(player, 8.0D * magnetCount);
            }
        }
    }

    private static void syncModifier(AttributeInstance attribute, ResourceLocation id,
            double amount, AttributeModifier.Operation operation) {
        if (attribute == null) return;
        AttributeModifier existing = attribute.getModifier(id);
        if (amount == 0.0D) {
            if (existing != null) attribute.removeModifier(id);
            return;
        }
        if (existing != null && existing.amount() == amount && existing.operation() == operation) return;
        attribute.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
    }

    private static void pullNearbyDrops(ServerPlayer player, double radius) {
        AABB area = player.getBoundingBox().inflate(radius);
        Vec3 target = new Vec3(player.getX(), player.getY() + player.getBbHeight() * 0.5D, player.getZ());
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, area,
                e -> e.isAlive() && !e.hasPickUpDelay() && !e.getPersistentData().getBoolean("PreventRemoteMovement"))) {
            Vec3 delta = target.subtract(item.position());
            double distSqr = delta.lengthSqr();
            if (distSqr < 0.04D) continue;
            double dist = Math.sqrt(distSqr);
            double speed = dist < 1.5D ? 0.45D : Math.min(0.65D, 0.25D + 0.04D * (radius - Math.min(radius, dist)));
            item.setDeltaMovement(delta.scale(speed / dist));
            item.hasImpulse = true;
        }
        for (ExperienceOrb orb : player.level().getEntitiesOfClass(ExperienceOrb.class, area, ExperienceOrb::isAlive)) {
            Vec3 delta = target.subtract(orb.position());
            double distSqr = delta.lengthSqr();
            if (distSqr < 0.04D) continue;
            double dist = Math.sqrt(distSqr);
            orb.setDeltaMovement(delta.scale(0.55D / dist));
            orb.hasImpulse = true;
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        // Shared cooldown survives respawn. Flight uses a transient, independently removable attribute.
        var previous = event.getOriginal().getPersistentData();
        var next = event.getEntity().getPersistentData();
        next.putLong(CarroteAdvancedEffects.ABSORPTION_READY, previous.getLong(CarroteAdvancedEffects.ABSORPTION_READY));
        next.putLong(STEEL_READY, previous.getLong(STEEL_READY));
        next.putLong(HELMET_STEEL_READY, previous.getLong(HELMET_STEEL_READY));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void smelt(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || !event.getState().is(ORES)
                || !has(player, CarroteCuriosItems.SMELTING)) return;
        var extra = new ArrayList<ItemEntity>();
        for (ItemEntity drop : event.getDrops()) {
            ItemStack input = drop.getItem();
            var recipeInput = new SingleRecipeInput(input);
            var recipe = event.getLevel().getRecipeManager().getRecipeFor(RecipeType.SMELTING, recipeInput, event.getLevel());
            if (recipe.isEmpty()) continue;
            ItemStack output = recipe.get().value().assemble(recipeInput, event.getLevel().registryAccess());
            if (output.isEmpty()) continue;
            int remaining = input.getCount() * output.getCount();
            int first = Math.min(remaining, output.getMaxStackSize());
            drop.setItem(output.copyWithCount(first));
            remaining -= first;
            while (remaining > 0) {
                int count = Math.min(remaining, output.getMaxStackSize());
                extra.add(new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), output.copyWithCount(count)));
                remaining -= count;
            }
        }
        event.getDrops().addAll(extra);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        syncCooldowns(event.getEntity());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        syncCooldowns(event.getEntity());
    }
}
