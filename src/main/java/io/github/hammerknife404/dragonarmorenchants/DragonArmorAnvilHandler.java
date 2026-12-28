package io.github.hammerknife404.dragonarmorenchants;

import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Infusion;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import org.jetbrains.annotations.Nullable;

/** Dragon armor + enchanted book. Runs on both sides: the client works out the same result for its screen. */
public final class DragonArmorAnvilHandler {
    private DragonArmorAnvilHandler() {}

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack armor = event.getLeft();
        ItemStack book = event.getRight();
        if (!book.is(Items.ENCHANTED_BOOK)) return;
        Piece piece = DragonArmorMatcher.pieceOf(armor);
        if (piece == null) return;

        // Ice and Fire's dragon armor stacks to 64, and an anvil takes the whole stack: one piece per book.
        Infusion infusion = armor.getCount() != 1 ? null : EnchantRules.infuse(piece,
                DragonArmorMatcher.read(EnchantmentHelper.getEnchantmentsForCrafting(armor)),
                DragonArmorMatcher.read(EnchantmentHelper.getEnchantmentsForCrafting(book)),
                Config.rules(armor.is(DragonArmorMatcher.DISCOUNTED_METALS)));
        if (infusion == null) {
            // Not left to vanilla, which lets creative players put any enchantment on anything.
            event.setCanceled(true);
            return;
        }

        HolderLookup.RegistryLookup<Enchantment> registry =
                event.getPlayer().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack result = armor.copy();
        ItemEnchantments.Mutable enchantments =
                new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(armor));
        infusion.changes().forEach((ench, level) ->
                enchantments.set(registry.getOrThrow(DragonArmorMatcher.key(ench)), level));
        EnchantmentHelper.setEnchantments(result, enchantments.toImmutable());
        rename(result, event.getName());

        event.setOutput(result);
        event.setCost(infusion.cost());
        event.setMaterialCost(1);
    }

    /** As vanilla renames, but free: its extra level would push a full 39-level book past "Too Expensive!". */
    private static void rename(ItemStack result, @Nullable String name) {
        if (name == null || StringUtil.isBlank(name)) result.remove(DataComponents.CUSTOM_NAME);
        else if (!name.equals(result.getHoverName().getString()))
            result.set(DataComponents.CUSTOM_NAME, Component.literal(name));
    }
}
