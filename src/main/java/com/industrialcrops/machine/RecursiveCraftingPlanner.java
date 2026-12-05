package com.industrialcrops.machine;

import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** A bounded, side-effect-free crafting search. Inventory mutations belong to the caller. */
public final class RecursiveCraftingPlanner {
    public record Plan(List<ItemStack> withdrawn, List<ItemStack> outputs, int operations) {}
    private record RecipeEntry(CraftingRecipe recipe, ItemStack result) {}

    private static final AbstractContainerMenu DUMMY_MENU = new AbstractContainerMenu(null, -1) {
        @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
        @Override public boolean stillValid(Player player) { return false; }
    };

    private static WeakReference<RecipeManager> cachedManagerRef = new WeakReference<>(null);
    private static int cachedRecipeCount = -1;
    private static CraftingRecipe cachedFirstRecipe;
    private static CraftingRecipe cachedLastRecipe;
    private static Map<Item, List<RecipeEntry>> cachedRecipes = Map.of();

    private final Level level;
    private final Map<Item, List<RecipeEntry>> recipes;
    private final int originalSize;
    private final int[] stockOriginalIndex;
    private final ItemStack[] stockTemplates;
    private final int[] stockInitialCounts;
    private final int[] stockCounts;
    private final Map<Item, int[]> stockByItem;

    private ItemStack[] genStacks = new ItemStack[16];
    private int[] genCounts = new int[16];
    private int genSize;

    private int[] undoLog = new int[64];
    private int undoSize;

    private final Set<Item> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private int budget = 12000, operations;
    private ItemStack missing = ItemStack.EMPTY;

    public RecursiveCraftingPlanner(Level level, List<ItemStack> stock) {
        this.level = level;
        this.recipes = getOrBuildRecipeIndex(level);
        this.originalSize = stock.size();
        int nonEmpty = 0;
        for (int i = 0; i < originalSize; i++) {
            if (!stock.get(i).isEmpty()) nonEmpty++;
        }
        this.stockOriginalIndex = new int[nonEmpty];
        this.stockTemplates = new ItemStack[nonEmpty];
        this.stockInitialCounts = new int[nonEmpty];
        this.stockCounts = new int[nonEmpty];
        Map<Item, List<Integer>> byItemTemp = new IdentityHashMap<>();
        int compact = 0;
        for (int i = 0; i < originalSize; i++) {
            ItemStack stack = stock.get(i);
            if (stack.isEmpty()) continue;
            stockOriginalIndex[compact] = i;
            stockTemplates[compact] = stack.copyWithCount(1);
            int count = stack.getCount();
            stockInitialCounts[compact] = count;
            stockCounts[compact] = count;
            byItemTemp.computeIfAbsent(stack.getItem(), k -> new ArrayList<>(2)).add(compact);
            compact++;
        }
        this.stockByItem = new IdentityHashMap<>(byItemTemp.size() * 2 + 1);
        for (var entry : byItemTemp.entrySet()) {
            List<Integer> list = entry.getValue();
            int[] arr = new int[list.size()];
            for (int j = 0; j < arr.length; j++) arr[j] = list.get(j);
            this.stockByItem.put(entry.getKey(), arr);
        }
    }

    private static Map<Item, List<RecipeEntry>> getOrBuildRecipeIndex(Level level) {
        RecipeManager manager = level.getRecipeManager();
        List<CraftingRecipe> all = manager.getAllRecipesFor(RecipeType.CRAFTING);
        int count = all.size();
        CraftingRecipe first = count > 0 ? all.get(0) : null;
        CraftingRecipe last = count > 0 ? all.get(count - 1) : null;
        synchronized (RecursiveCraftingPlanner.class) {
            if (cachedManagerRef.get() == manager
                    && cachedRecipeCount == count
                    && cachedFirstRecipe == first
                    && cachedLastRecipe == last) {
                return cachedRecipes;
            }
        }
        List<CraftingRecipe> sorted = new ArrayList<>(all);
        sorted.sort((a, b) -> compareIds(a.getId(), b.getId()));
        Map<Item, List<RecipeEntry>> index = new IdentityHashMap<>();
        var registries = level.registryAccess();
        for (int i = 0, size = sorted.size(); i < size; i++) {
            CraftingRecipe recipe = sorted.get(i);
            if (recipe.isSpecial() || !recipe.canCraftInDimensions(5, 5)) continue;
            ItemStack result = recipe.getResultItem(registries);
            if (!result.isEmpty()) {
                index.computeIfAbsent(result.getItem(), k -> new ArrayList<>(2))
                        .add(new RecipeEntry(recipe, result));
            }
        }
        synchronized (RecursiveCraftingPlanner.class) {
            cachedManagerRef = new WeakReference<>(manager);
            cachedRecipeCount = count;
            cachedFirstRecipe = first;
            cachedLastRecipe = last;
            cachedRecipes = index;
        }
        return index;
    }

    private static int compareIds(ResourceLocation a, ResourceLocation b) {
        int ns = a.getNamespace().compareTo(b.getNamespace());
        return ns != 0 ? ns : a.getPath().compareTo(b.getPath());
    }

    public ItemStack missing() { return missing; }
    public boolean limited() { return budget <= 0; }

    public Plan plan(ItemStack target, int amount) {
        if (target.isEmpty() || amount < 1 || amount > 64) return null;
        for (int i = 0; i < amount; i++) if (takeExact(target, 0).isEmpty()) return null;
        List<ItemStack> withdrawn = new ArrayList<>(Collections.nCopies(originalSize, ItemStack.EMPTY));
        for (int k = 0; k < stockOriginalIndex.length; k++) {
            int taken = stockInitialCounts[k] - stockCounts[k];
            if (taken > 0) {
                withdrawn.set(stockOriginalIndex[k], stockTemplates[k].copyWithCount(taken));
            }
        }
        List<ItemStack> outputs = new ArrayList<>(genSize + 1);
        for (int g = 0; g < genSize; g++) {
            if (genCounts[g] > 0) {
                outputs.add(genStacks[g].copyWithCount(genCounts[g]));
            }
        }
        outputs.add(target.copyWithCount(amount));
        return new Plan(withdrawn, outputs, operations);
    }

    private void recordUndo(int entry) {
        if (undoSize == undoLog.length) {
            undoLog = Arrays.copyOf(undoLog, undoLog.length << 1);
        }
        undoLog[undoSize++] = entry;
    }

    private void addGenerated(ItemStack stack) {
        if (stack.isEmpty()) return;
        if (genSize == genStacks.length) {
            int next = genStacks.length << 1;
            genStacks = Arrays.copyOf(genStacks, next);
            genCounts = Arrays.copyOf(genCounts, next);
        }
        genStacks[genSize] = stack.copyWithCount(1);
        genCounts[genSize] = stack.getCount();
        genSize++;
    }

    private void rollback(int savedUndo, int savedGenSize, int savedOps) {
        while (undoSize > savedUndo) {
            int entry = undoLog[--undoSize];
            if (entry >= 0) stockCounts[entry]++;
            else genCounts[~entry]++;
        }
        while (genSize > savedGenSize) {
            genStacks[--genSize] = null;
        }
        operations = savedOps;
    }

    private ItemStack takeExact(ItemStack target, int depth) {
        ItemStack found = takeExisting(target);
        if (!found.isEmpty()) return found;
        if (depth > 24 || --budget <= 0 || !active.add(target.getItem())) return ItemStack.EMPTY;
        try {
            List<RecipeEntry> list = recipes.get(target.getItem());
            if (list != null) {
                for (int i = 0, size = list.size(); i < size; i++) {
                    RecipeEntry entry = list.get(i);
                    if (!ItemStack.isSameItemSameTags(entry.result(), target)) continue;
                    int savedUndo = undoSize, savedGen = genSize, savedOps = operations;
                    if (craft(entry.recipe(), depth + 1)) {
                        found = takeExisting(target);
                        if (!found.isEmpty()) return found;
                    }
                    rollback(savedUndo, savedGen, savedOps);
                    if (budget <= 0) break;
                }
            }
            if (missing.isEmpty()) missing = target.copyWithCount(1);
            return ItemStack.EMPTY;
        } finally {
            active.remove(target.getItem());
        }
    }

    private ItemStack takeExisting(ItemStack target) {
        for (int g = 0; g < genSize; g++) {
            if (genCounts[g] > 0 && ItemStack.isSameItemSameTags(genStacks[g], target)) {
                genCounts[g]--;
                recordUndo(~g);
                return genStacks[g].copy();
            }
        }
        int[] indices = stockByItem.get(target.getItem());
        if (indices != null) {
            for (int i = 0; i < indices.length; i++) {
                int k = indices[i];
                if (stockCounts[k] > 0 && ItemStack.isSameItemSameTags(stockTemplates[k], target)) {
                    stockCounts[k]--;
                    recordUndo(k);
                    return stockTemplates[k].copy();
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private boolean craft(CraftingRecipe recipe, int depth) {
        if (--budget <= 0) return false;
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 5;
        int height = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : (recipe.getIngredients().size() + 4) / 5;
        if (width < 1 || height < 1 || width > 5 || height > 5) return false;
        ItemStack[] grid = new ItemStack[width * height];
        Arrays.fill(grid, ItemStack.EMPTY);
        return fill(recipe, grid, width, height, 0, depth);
    }

    private boolean fill(CraftingRecipe recipe, ItemStack[] grid, int width, int height, int index, int depth) {
        if (--budget <= 0) return false;
        var ingredients = recipe.getIngredients();
        if (index == ingredients.size()) {
            CraftingContainer input = new TransientCraftingContainer(DUMMY_MENU, width, height);
            for (int i = 0; i < grid.length; i++) input.setItem(i, grid[i]);
            if (!recipe.matches(input, level)) return false;
            ItemStack result = recipe.assemble(input, level.registryAccess());
            if (result.isEmpty()) return false;
            addGenerated(result);
            for (ItemStack remainder : recipe.getRemainingItems(input)) {
                if (!remainder.isEmpty()) addGenerated(remainder);
            }
            operations++;
            return true;
        }
        Ingredient ingredient = ingredients.get(index);
        if (ingredient.isEmpty()) return fill(recipe, grid, width, height, index + 1, depth);
        List<ItemStack> choices = new ArrayList<>();
        for (int g = 0; g < genSize; g++) {
            if (genCounts[g] > 0 && ingredient.test(genStacks[g]) && !containsChoice(choices, genStacks[g])) {
                choices.add(genStacks[g]);
            }
        }
        for (int k = 0; k < stockTemplates.length; k++) {
            if (stockCounts[k] > 0 && ingredient.test(stockTemplates[k]) && !containsChoice(choices, stockTemplates[k])) {
                choices.add(stockTemplates[k]);
            }
        }
        for (ItemStack stack : ingredient.getItems()) {
            if (!containsChoice(choices, stack)) {
                choices.add(stack.copyWithCount(1));
            }
        }
        for (int i = 0, size = choices.size(); i < size; i++) {
            ItemStack choice = choices.get(i);
            int savedUndo = undoSize, savedGen = genSize, savedOps = operations;
            ItemStack taken = takeExact(choice, depth);
            if (!taken.isEmpty()) {
                grid[index] = taken;
                if (fill(recipe, grid, width, height, index + 1, depth)) return true;
            }
            grid[index] = ItemStack.EMPTY;
            rollback(savedUndo, savedGen, savedOps);
            if (budget <= 0) break;
        }
        return false;
    }

    private static boolean containsChoice(List<ItemStack> choices, ItemStack candidate) {
        for (int i = 0, size = choices.size(); i < size; i++) {
            if (ItemStack.isSameItemSameTags(choices.get(i), candidate)) return true;
        }
        return false;
    }
}
