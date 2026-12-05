package com.industrialcrops.curios;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.fml.ModList;
import java.util.function.Supplier;

public final class CarroteCuriosEffects {
    public static final String STEEL_READY = "carrote_curios:steel_ready";
    public static final String HELMET_STEEL_READY = "carrote_curios:helmet_steel_ready";
    public static final String SPENT = "CarroteSubstituteSpent";
    private static volatile Boolean curiosLoadedCache;

    private CarroteCuriosEffects() {}

    public static boolean curiosLoaded() {
        Boolean cached = curiosLoadedCache;
        if (cached == null) {
            cached = ModList.get().isLoaded("curios");
            curiosLoadedCache = cached;
        }
        return cached;
    }

    public static boolean has(LivingEntity entity, Supplier<? extends Item> item) {
        return entity != null && normallyEquipped(entity, item.get());
    }

    private record AccessoryRef(ItemStack stack, java.util.function.Consumer<ItemStack> save) {
        private void commit() { save.accept(stack); }
    }

    private static AccessoryRef direct(ItemStack stack) { return new AccessoryRef(stack, ignored -> {}); }

    private static java.util.List<ItemStack> activeBags(LivingEntity entity) {
        var bags = new java.util.ArrayList<ItemStack>();
        if (entity == null) return bags;
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        if (entity.getOffhandItem().is(ultimate)) bags.add(entity.getOffhandItem());
        if (curiosLoaded()) CuriosIntegration.visitStacks(entity, false, stack -> {
            if (stack.is(ultimate) && !bags.contains(stack)) bags.add(stack);
            return false;
        });
        return bags;
    }

    private static void addContents(java.util.List<AccessoryRef> result, ItemStack bag, LivingEntity entity) {
        var contents = UltimateCarroteStorage.contents(bag, entity.registryAccess());
        for (int i = 0; i < contents.size(); i++) {
            ItemStack stack = contents.get(i);
            if (!UltimateCarroteStorage.accepts(stack)) continue;
            int index = i;
            result.add(new AccessoryRef(stack, changed -> UltimateCarroteStorage.replace(bag, index, changed, entity.registryAccess())));
        }
    }

    private static java.util.List<AccessoryRef> ultimateSources(LivingEntity entity) {
        var result = new java.util.ArrayList<AccessoryRef>();
        var bags = activeBags(entity);
        if (bags.isEmpty()) return result;
        for (var bag : bags) addContents(result, bag, entity);
        if (entity instanceof Player player) for (var stack : player.getInventory().items) {
            if (UltimateCarroteStorage.accepts(stack)) result.add(direct(stack));
        }
        return result;
    }

    private static boolean hasActiveHelmet(LivingEntity entity) {
        if (entity == null) return false;
        Item helmet = CarroteCuriosItems.HELMET.get();
        if (entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(helmet)) return true;
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        ItemStack offhand = entity.getOffhandItem();
        boolean hasUltimate = offhand.is(ultimate);
        if (hasUltimate && UltimateCarroteStorage.containsItem(offhand, helmet, entity.registryAccess())) return true;
        if (curiosLoaded()) {
            boolean[] foundUltimate = { hasUltimate };
            if (CuriosIntegration.visitStacks(entity, false, stack -> {
                if (stack.is(ultimate)) {
                    foundUltimate[0] = true;
                    return stack != offhand && UltimateCarroteStorage.containsItem(stack, helmet, entity.registryAccess());
                }
                return false;
            })) {
                return true;
            }
            hasUltimate = foundUltimate[0];
        }
        if (hasUltimate && entity instanceof Player player) {
            for (var stack : player.getInventory().items) {
                if (stack.is(helmet)) return true;
            }
        }
        return false;
    }

    private static AccessoryRef helmetRef(LivingEntity entity) {
        if (entity == null) return direct(ItemStack.EMPTY);
        var worn = entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if (worn.is(CarroteCuriosItems.HELMET.get())) return direct(worn);
        for (var ref : ultimateSources(entity)) {
            if (ref.stack().is(CarroteCuriosItems.HELMET.get())) return ref;
        }
        return direct(ItemStack.EMPTY);
    }

    public static ItemStack activeHelmet(LivingEntity entity) { return helmetRef(entity).stack(); }

    public static ItemStack copiedCarrote(LivingEntity entity) {
        if (!hasActiveHelmet(entity)) return ItemStack.EMPTY;
        if (curiosLoaded()) {
            ItemStack[] preferred = { null };
            if (CuriosIntegration.visitStacks(entity, true, stack -> {
                if (copyable(stack)) {
                    preferred[0] = stack;
                    return true;
                }
                return false;
            })) {
                return effectiveCopy(preferred[0]);
            }
        }
        ItemStack offhandStack = entity.getOffhandItem();
        var offhand = effectiveCopy(offhandStack);
        if (!offhand.isEmpty()) return offhand;
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        boolean hasUltimate = offhandStack.is(ultimate);
        if (hasUltimate) {
            ItemStack found = UltimateCarroteStorage.firstEffectiveCopy(offhandStack, entity.registryAccess());
            if (!found.isEmpty()) return found;
        }
        if (curiosLoaded()) {
            boolean[] foundUltimate = { hasUltimate };
            ItemStack[] bagCopy = { ItemStack.EMPTY };
            if (CuriosIntegration.visitStacks(entity, false, stack -> {
                if (stack.is(ultimate)) {
                    foundUltimate[0] = true;
                    if (stack != offhandStack) {
                        ItemStack found = UltimateCarroteStorage.firstEffectiveCopy(stack, entity.registryAccess());
                        if (!found.isEmpty()) {
                            bagCopy[0] = found;
                            return true;
                        }
                    }
                }
                return false;
            })) {
                return bagCopy[0];
            }
            hasUltimate = foundUltimate[0];
        }
        if (hasUltimate && entity instanceof Player player) {
            for (var stack : player.getInventory().items) {
                if (!UltimateCarroteStorage.accepts(stack)) continue;
                ItemStack chosen = effectiveCopy(stack);
                if (!chosen.isEmpty()) return chosen;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean copyable(ItemStack stack) {
        return UltimateCarroteStorage.accepts(stack) && !stack.is(CarroteCuriosItems.HELMET.get());
    }

    static boolean isEffectiveCopyItem(Item item) {
        return item == CarroteCuriosItems.STRENGTH.get() || item == CarroteCuriosItems.AIRBORNE.get()
                || item == CarroteCuriosItems.POWER.get() || item == CarroteCuriosItems.GREED.get()
                || item == CarroteCuriosItems.LUCK.get() || item == CarroteCuriosItems.ARCANE.get()
                || item == CarroteCuriosItems.STEEL.get() || item == CarroteCuriosItems.SUBSTITUTE.get()
                || item == CarroteCuriosItems.SWIFT.get() || item == CarroteCuriosItems.HASTE.get()
                || item == CarroteCuriosItems.MAGNET.get() || item == CarroteCuriosItems.REACH.get()
                || item == CarroteCuriosItems.VAMPIRE.get();
    }

    /** Only abilities with an additional numeric effect or independent charge can be copied.
     * Resolve slot priority first: an ineffective preferred target must not silently copy the offhand instead.
     */
    private static ItemStack effectiveCopy(ItemStack stack) {
        return !stack.isEmpty() && isEffectiveCopyItem(stack.getItem()) ? stack : ItemStack.EMPTY;
    }

    public static int count(LivingEntity entity, Supplier<? extends Item> item) {
        if (entity == null) return 0;
        Item accessory = item.get();
        if (!normallyEquipped(entity, accessory)) return 0;
        return isEffectiveCopyItem(accessory) && copiedCarrote(entity).is(accessory) ? 2 : 1;
    }

    public static boolean ultimateActive(LivingEntity entity) {
        if (entity == null) return false;
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        if (entity.getOffhandItem().is(ultimate)) return true;
        return curiosLoaded() && CuriosIntegration.visitStacks(entity, false, stack -> stack.is(ultimate));
    }

    private static boolean normallyEquipped(LivingEntity entity, Item accessory) {
        if (entity == null) return false;
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        if (accessory == ultimate) return ultimateActive(entity);
        if (entity.getMainHandItem().is(accessory)) return true;
        ItemStack offhand = entity.getOffhandItem();
        if (offhand.is(accessory)) return true;
        boolean hasUltimate = offhand.is(ultimate);
        if (hasUltimate && UltimateCarroteStorage.containsItem(offhand, accessory, entity.registryAccess())) return true;
        if (curiosLoaded()) {
            boolean[] foundUltimate = { hasUltimate };
            if (CuriosIntegration.visitStacks(entity, false, stack -> {
                if (stack.is(accessory)) return true;
                if (stack.is(ultimate)) {
                    foundUltimate[0] = true;
                    return stack != offhand && UltimateCarroteStorage.containsItem(stack, accessory, entity.registryAccess());
                }
                return false;
            })) {
                return true;
            }
            hasUltimate = foundUltimate[0];
        }
        if (hasUltimate && entity instanceof Player player) {
            for (var stack : player.getInventory().items) {
                if (stack.is(accessory) && UltimateCarroteStorage.accepts(stack)) return true;
            }
        }
        return false;
    }

    public static float finalDamage(LivingEntity attacker, float damage) {
        if (damage <= 0) return damage;
        double adjusted = damage + 4 * count(attacker, CarroteCuriosItems.STRENGTH)
                + (attacker.onGround() ? -2 : 6) * count(attacker, CarroteCuriosItems.AIRBORNE);
        return (float) Math.min(Float.MAX_VALUE, Math.max(0, adjusted)
                * Math.pow(1.5, count(attacker, CarroteCuriosItems.POWER)));
    }

    public static boolean blockAttack(Player player) {
        if (player.level().isClientSide) return false;
        Item steel = CarroteCuriosItems.STEEL.get();
        if (!normallyEquipped(player, steel)) return false;
        long now = player.level().getGameTime();
        if (player.getPersistentData().getLong(STEEL_READY) <= now) {
            player.getPersistentData().putLong(STEEL_READY, now + 200L);
            player.getCooldowns().addCooldown(steel, 200);
            return true;
        }
        if (copiedCarrote(player).is(steel) && player.getPersistentData().getLong(HELMET_STEEL_READY) <= now) {
            player.getPersistentData().putLong(HELMET_STEEL_READY, now + 200L);
            player.getCooldowns().addCooldown(CarroteCuriosItems.HELMET.get(), 200);
            return true;
        }
        return false;
    }

    private static java.util.List<AccessoryRef> activeRefs(LivingEntity entity) {
        var refs = new java.util.ArrayList<AccessoryRef>();
        if (entity == null) return refs;
        refs.add(direct(entity.getOffhandItem()));
        refs.add(direct(entity.getMainHandItem()));
        if (curiosLoaded()) CuriosIntegration.visitStacks(entity, false, stack -> {
            refs.add(direct(stack));
            return false;
        });
        refs.addAll(ultimateSources(entity));
        return refs;
    }

    public static java.util.List<ItemStack> activeStacks(LivingEntity entity) {
        return activeRefs(entity).stream().map(AccessoryRef::stack).toList();
    }

    private static java.util.List<AccessoryRef> carriedRefs(Player player) {
        var refs = new java.util.ArrayList<AccessoryRef>();
        var bags = new java.util.ArrayList<ItemStack>();
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            refs.add(direct(stack));
            if (stack.is(ultimate) && !bags.contains(stack)) bags.add(stack);
        }
        if (curiosLoaded()) CuriosIntegration.visitStacks(player, false, stack -> {
            refs.add(direct(stack));
            if (stack.is(ultimate) && !bags.contains(stack)) bags.add(stack);
            return false;
        });
        for (var bag : bags) addContents(refs, bag, player);
        return refs;
    }

    @SuppressWarnings("deprecation")
    public static boolean isSpent(ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.getUnsafe().getBoolean(SPENT);
    }

    private static void spent(ItemStack stack, boolean value) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                stack, tag -> { if (value) tag.putBoolean(SPENT, true); else tag.remove(SPENT); });
    }

    public static boolean saveFromDeath(Player player) {
        if (player.level().isClientSide) return false;
        // A same-kind accessory is one source; the helmet has its own independent charge.
        AccessoryRef original = activeRefs(player).stream().filter(ref -> ref.stack().is(CarroteCuriosItems.SUBSTITUTE.get()))
                .findFirst().orElse(direct(ItemStack.EMPTY));
        AccessoryRef helmet = helmetRef(player);
        AccessoryRef charge = !original.stack().isEmpty() && !isSpent(original.stack()) ? original
                : copiedCarrote(player).is(CarroteCuriosItems.SUBSTITUTE.get()) && !isSpent(helmet.stack()) ? helmet : direct(ItemStack.EMPTY);
        if (charge.stack().isEmpty()) return false;
        spent(charge.stack(), true);
        charge.commit();
        player.getInventory().setChanged();
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.fallDistance = 0;
        player.invulnerableTime = 20;
        updateSubstituteCooldowns(player);
        return true;
    }

    public static void resetCarriedCharges(Player player) {
        for (var ref : carriedRefs(player)) {
            ItemStack stack = ref.stack();
            if ((stack.is(CarroteCuriosItems.SUBSTITUTE.get()) || stack.is(CarroteCuriosItems.HELMET.get())) && isSpent(stack)) {
                spent(stack, false);
                ref.commit();
            }
        }
        player.getInventory().setChanged();
        player.getCooldowns().removeCooldown(CarroteCuriosItems.SUBSTITUTE.get());
        player.getCooldowns().removeCooldown(CarroteCuriosItems.HELMET.get());
    }

    /** Keep the vanilla pearl-style overlay full while the carried item's persistent charge is spent. */
    public static void updateSubstituteCooldowns(Player player) {
        Item substitute = CarroteCuriosItems.SUBSTITUTE.get();
        Item helmet = CarroteCuriosItems.HELMET.get();
        Item ultimate = CarroteCuriosItems.ULTIMATE.get();
        boolean[] spentFlags = new boolean[2]; // [0] = substitute, [1] = helmet
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && (!spentFlags[0] || !spentFlags[1]); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            checkSpentStack(player, stack, substitute, helmet, ultimate, spentFlags);
        }
        if ((!spentFlags[0] || !spentFlags[1]) && curiosLoaded()) {
            CuriosIntegration.visitStacks(player, false, stack -> {
                checkSpentStack(player, stack, substitute, helmet, ultimate, spentFlags);
                return spentFlags[0] && spentFlags[1];
            });
        }
        applySubstituteCooldown(player, substitute, spentFlags[0], true);
        applySubstituteCooldown(player, helmet, spentFlags[1], false);
    }

    private static void checkSpentStack(Player player, ItemStack stack, Item substitute, Item helmet, Item ultimate, boolean[] spentFlags) {
        if (!spentFlags[0] && stack.is(substitute) && isSpent(stack)) {
            spentFlags[0] = true;
        } else if (!spentFlags[1] && stack.is(helmet) && isSpent(stack)) {
            spentFlags[1] = true;
        } else if (stack.is(ultimate)) {
            if (!spentFlags[0] && UltimateCarroteStorage.containsSpent(stack, substitute, player.registryAccess())) spentFlags[0] = true;
            if (!spentFlags[1] && UltimateCarroteStorage.containsSpent(stack, helmet, player.registryAccess())) spentFlags[1] = true;
        }
    }

    private static void applySubstituteCooldown(Player player, Item item, boolean spent, boolean isSubstitute) {
        if (spent) {
            if (player.getCooldowns().getCooldownPercent(item, 0) < 0.99F) player.getCooldowns().addCooldown(item, 1_000_000);
        } else if (isSubstitute || player.getPersistentData().getLong(HELMET_STEEL_READY) <= player.level().getGameTime()) {
            if (player.getCooldowns().isOnCooldown(item)) player.getCooldowns().removeCooldown(item);
        }
    }

    /** Restore the visual timer after login/respawn without resetting it every tick. */
    public static void syncCooldowns(Player player) {
        if (player.level().isClientSide) return;
        long remaining = player.getPersistentData().getLong(STEEL_READY) - player.level().getGameTime();
        if (remaining > 0) {
            player.getCooldowns().addCooldown(CarroteCuriosItems.STEEL.get(), (int) Math.min(200, remaining));
        }
        long helmetRemaining = player.getPersistentData().getLong(HELMET_STEEL_READY) - player.level().getGameTime();
        if (helmetRemaining > 0) player.getCooldowns().addCooldown(CarroteCuriosItems.HELMET.get(), (int) Math.min(200, helmetRemaining));
        updateSubstituteCooldowns(player);
    }

    /** The actual held tool is never enchanted or mutated. Silk Touch retains vanilla precedence. */
    public static ItemStack fortuneTool(ItemStack tool, LivingEntity player) {
        int copies = count(player, CarroteCuriosItems.GREED);
        if (copies <= 0) return tool;
        ItemStack copy = tool.copy();
        // Empty hand still receives Fortune through a temporary loot-only tool.
        if (copy.isEmpty()) copy = new ItemStack(net.minecraft.world.item.Items.STICK);
        var fortune = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FORTUNE);
        int level = 3 * copies;
        if (copy.getEnchantmentLevel(fortune) < level) copy.enchant(fortune, level);
        return copy;
    }

    public static void boostEnchantments(ItemStack stack, int levels) {
        ItemEnchantments original = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (original.isEmpty()) return;
        ItemEnchantments.Mutable boosted = new ItemEnchantments.Mutable(original);
        original.entrySet().forEach(entry -> boosted.set(entry.getKey(), Math.min(255, entry.getIntValue() + levels)));
        EnchantmentHelper.setEnchantments(stack, boosted.toImmutable());
    }
}
