package com.industrialcrops.curios;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;

import static com.industrialcrops.curios.CarroteCuriosEffects.*;

public final class CarroteCuriosEvents {
    private static final String FLIGHT_GRANTED = "carrote_curios:flight_granted";
    private static final UUID SWIFT_SPEED_ID = UUID.fromString("4a6b7310-7b31-4f88-9b7a-100000000001");
    private static final UUID SWIFT_STEP_ID = UUID.fromString("4a6b7310-7b31-4f88-9b7a-100000000002");
    private static final UUID HASTE_ATTACK_ID = UUID.fromString("4a6b7310-7b31-4f88-9b7a-100000000003");
    private static final UUID REACH_BLOCK_ID = UUID.fromString("4a6b7310-7b31-4f88-9b7a-100000000004");
    private static final UUID REACH_ENTITY_ID = UUID.fromString("4a6b7310-7b31-4f88-9b7a-100000000005");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void incoming(LivingAttackEvent event) {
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
    public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (saveFromDeath(player)) event.setCanceled(true);
        else resetCarriedCharges(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void peacefulSpawns(net.minecraftforge.event.entity.living.MobSpawnEvent.PositionCheck event) {
        if (protectedSpawn(event, event.getSpawnType())) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void peacefulFinalize(net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn event) {
        if (protectedSpawn(event, event.getSpawnType())) event.setSpawnCancelled(true);
    }

    private static boolean protectedSpawn(net.minecraftforge.event.entity.living.MobSpawnEvent event,
            net.minecraft.world.entity.MobSpawnType reason) {
        if (reason != net.minecraft.world.entity.MobSpawnType.NATURAL
                || event.getEntity().getType().getCategory() != net.minecraft.world.entity.MobCategory.MONSTER
                || event.getEntity().getType().is(net.minecraftforge.common.Tags.EntityTypes.BOSSES)) return false;
        for (var player : event.getLevel().getLevel().players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(event.getX(), event.getY(), event.getZ()) <= 32 * 32
                    && has(player, CarroteCuriosItems.PEACE)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void villageLoot(net.minecraftforge.event.LootTableLoadEvent event) {
        if (!event.getName().getNamespace().equals("minecraft") || !event.getName().getPath().startsWith("chests/village/")) return;
        var pool = net.minecraft.world.level.storage.loot.LootPool.lootPool().name("carrote_curios:village_carrote")
                .setRolls(net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(1))
                .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(0.25F));
        CarroteCuriosItems.ITEMS.getEntries().forEach(item -> pool.add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(item.get())));
        event.getTable().addPool(pool.build());
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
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
        var abilities = player.getAbilities();
        var data = player.getPersistentData();
        boolean equipped = has(player, CarroteCuriosItems.FLIGHT);
        if (equipped && !abilities.mayfly) {
            data.putBoolean(FLIGHT_GRANTED, true);
            abilities.mayfly = true;
            player.onUpdateAbilities();
        } else if (!equipped && data.getBoolean(FLIGHT_GRANTED)) {
            data.remove(FLIGHT_GRANTED);
            if (!player.isCreative() && !player.isSpectator()) {
                abilities.mayfly = false;
                abilities.flying = false;
                player.onUpdateAbilities();
            }
        }
        if (player.isOnFire() && has(player, CarroteCuriosItems.FIRE_PROTECTION)) {
            player.clearFire();
        }
        int swiftCount = count(player, CarroteCuriosItems.SWIFT);
        syncModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SWIFT_SPEED_ID, "carrote_curios:swift_speed",
                swiftCount > 0 ? 0.35D * swiftCount : 0.0D, AttributeModifier.Operation.MULTIPLY_BASE);
        syncModifier(player.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get()), SWIFT_STEP_ID, "carrote_curios:swift_step",
                swiftCount > 0 ? 0.5D : 0.0D, AttributeModifier.Operation.ADDITION);

        int hasteCount = count(player, CarroteCuriosItems.HASTE);
        syncModifier(player.getAttribute(Attributes.ATTACK_SPEED), HASTE_ATTACK_ID, "carrote_curios:haste_attack_speed",
                hasteCount > 0 ? 0.20D * hasteCount : 0.0D, AttributeModifier.Operation.MULTIPLY_BASE);

        int reachCount = count(player, CarroteCuriosItems.REACH);
        syncModifier(player.getAttribute(ForgeMod.BLOCK_REACH.get()), REACH_BLOCK_ID, "carrote_curios:reach_block",
                reachCount > 0 ? 3.0D * reachCount : 0.0D, AttributeModifier.Operation.ADDITION);
        syncModifier(player.getAttribute(ForgeMod.ENTITY_REACH.get()), REACH_ENTITY_ID, "carrote_curios:reach_entity",
                reachCount > 0 ? 2.0D * reachCount : 0.0D, AttributeModifier.Operation.ADDITION);

        if ((player.tickCount & 1) == 0 && player.isAlive() && !player.isSpectator() && !player.isShiftKeyDown()) {
            int magnetCount = count(player, CarroteCuriosItems.MAGNET);
            if (magnetCount > 0) {
                pullNearbyDrops(player, 8.0D * magnetCount);
            }
        }
    }

    private static void syncModifier(AttributeInstance attribute, UUID id, String name,
            double amount, AttributeModifier.Operation operation) {
        if (attribute == null) return;
        AttributeModifier existing = attribute.getModifier(id);
        if (amount == 0.0D) {
            if (existing != null) attribute.removeModifier(id);
            return;
        }
        if (existing != null && existing.getAmount() == amount && existing.getOperation() == operation) return;
        if (existing != null) attribute.removeModifier(id);
        attribute.addTransientModifier(new AttributeModifier(id, name, amount, operation));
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
        // Preserve independent steel charges across respawn.
        var previous = event.getOriginal().getPersistentData();
        var next = event.getEntity().getPersistentData();
        next.putLong(CarroteAdvancedEffects.ABSORPTION_READY, previous.getLong(CarroteAdvancedEffects.ABSORPTION_READY));
        next.putLong(STEEL_READY, previous.getLong(STEEL_READY));
        next.putLong(HELMET_STEEL_READY, previous.getLong(HELMET_STEEL_READY));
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
