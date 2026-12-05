package com.industrialcrops.item;

import com.industrialcrops.IndustrialCrops;
import com.industrialcrops.registry.ModItems;
import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fusion tool that can harvest natural unbreakable blocks while deliberately
 * refusing command-only/admin blocks listed in the protected tag.
 */
public final class FusionIngotPickaxeItem extends PickaxeItem {
    public static final TagKey<Block> PROTECTED_BLOCKS = TagKey.create(
            Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(IndustrialCrops.MOD_ID, "fusion_pickaxe_unbreakable")
    );
    public static final TagKey<Block> FORTUNE_BLOCKS = TagKey.create(
            Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(IndustrialCrops.MOD_ID, "fusion_pickaxe_fortune")
    );

    private static final Tier FUSION_TIER = new Tier() {
        @Override
        public int getUses() {
            return 8192;
        }

        @Override
        public float getSpeed() {
            return 64.0F;
        }

        @Override
        public float getAttackDamageBonus() {
            return 8.0F;
        }

        @Override
        public TagKey<Block> getIncorrectBlocksForDrops() {
            return BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        }

        @Override
        public int getEnchantmentValue() {
            return 30;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(ModItems.FUSION_INGOT.get());
        }
    };

    public FusionIngotPickaxeItem(Properties properties) {
        super(FUSION_TIER, properties.attributes(
                PickaxeItem.createAttributes(FUSION_TIER, 1.0F, -2.8F)));
    }

    public static boolean canBreak(BlockState state) {
        return !(state.getBlock() instanceof GameMasterBlock) && !state.is(PROTECTED_BLOCKS);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return canBreak(state);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return canBreak(state) ? FUSION_TIER.getSpeed() : 0.0F;
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return canBreak(state);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean selected) {
        super.inventoryTick(stack, level, entity, slotId, selected);
        ensureEnchantments(stack, level);
    }

    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        super.onCraftedBy(stack, level, player);
        ensureEnchantments(stack, level);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    private record CachedEnchantments(
            WeakReference<RegistryAccess> access,
            WeakReference<Holder<Enchantment>> silkTouch,
            WeakReference<Holder<Enchantment>> fortune
    ) {}

    private static volatile CachedEnchantments cachedEnchantments;

    private static Holder<Enchantment>[] resolveEnchantments(Level level) {
        RegistryAccess access = level.registryAccess();
        CachedEnchantments cached = cachedEnchantments;
        if (cached != null && cached.access.get() == access) {
            Holder<Enchantment> silk = cached.silkTouch.get();
            Holder<Enchantment> fortune = cached.fortune.get();
            if (silk != null && fortune != null) {
                @SuppressWarnings("unchecked")
                Holder<Enchantment>[] pair = new Holder[] {silk, fortune};
                return pair;
            }
        }
        var enchantments = access.lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> silk = enchantments.getOrThrow(Enchantments.SILK_TOUCH);
        Holder<Enchantment> fortune = enchantments.getOrThrow(Enchantments.FORTUNE);
        cachedEnchantments = new CachedEnchantments(
                new WeakReference<>(access),
                new WeakReference<>(silk),
                new WeakReference<>(fortune)
        );
        @SuppressWarnings("unchecked")
        Holder<Enchantment>[] pair = new Holder[] {silk, fortune};
        return pair;
    }

    public static void ensureEnchantments(ItemStack stack, Level level) {
        if (level.isClientSide) {
            return;
        }

        RegistryAccess access = level.registryAccess();
        Holder<Enchantment> silkTouch;
        Holder<Enchantment> fortune;
        CachedEnchantments cached = cachedEnchantments;
        if (cached != null && cached.access.get() == access
                && (silkTouch = cached.silkTouch.get()) != null
                && (fortune = cached.fortune.get()) != null) {
            // Fast path: zero allocations when cached holders are valid.
        } else {
            Holder<Enchantment>[] resolved = resolveEnchantments(level);
            silkTouch = resolved[0];
            fortune = resolved[1];
        }
        ItemEnchantments current = stack.getEnchantments();
        if (current.getLevel(silkTouch) < 1) {
            stack.enchant(silkTouch, 1);
        }
        if (current.getLevel(fortune) < 3) {
            stack.enchant(fortune, 3);
        }
    }

    /** Selects the mutually exclusive harvest enchantment on the loot-context copy. */
    public static void prepareHarvestTool(ItemStack stack, Level level, BlockState state) {
        if (level.isClientSide || !(stack.getItem() instanceof FusionIngotPickaxeItem)) {
            return;
        }
        boolean useFortune = state.is(FORTUNE_BLOCKS);
        Holder<Enchantment>[] resolved = resolveEnchantments(level);
        Holder<Enchantment> selected = useFortune ? resolved[1] : resolved[0];
        stack.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        stack.enchant(selected, useFortune ? 3 : 1);
    }
}
