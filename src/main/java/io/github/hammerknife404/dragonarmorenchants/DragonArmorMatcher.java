package io.github.hammerknife404.dragonarmorenchants;

import com.iafenvoy.iceandfire.item.DragonArmorItem;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;

/** Which items are dragon armor, and which of a stack's enchantments are ours. */
public final class DragonArmorMatcher {
    /** Metals the optional discount covers. */
    public static final TagKey<Item> DISCOUNTED_METALS = itemTag("discounted_metals");
    /** For addon armor that isn't an Ice and Fire {@link DragonArmorItem}: {@code dragon_armor_head} and so on. */
    private static final Map<Piece, TagKey<Item>> PIECE_TAGS = new EnumMap<>(Piece.class);

    private static final Map<Ench, ResourceKey<Enchantment>> KEYS = new EnumMap<>(Map.of(
            Ench.PROTECTION, Enchantments.PROTECTION,
            Ench.FIRE_PROTECTION, Enchantments.FIRE_PROTECTION,
            Ench.BLAST_PROTECTION, Enchantments.BLAST_PROTECTION,
            Ench.PROJECTILE_PROTECTION, Enchantments.PROJECTILE_PROTECTION,
            Ench.THORNS, Enchantments.THORNS,
            Ench.RESPIRATION, Enchantments.RESPIRATION,
            Ench.DEPTH_STRIDER, Enchantments.DEPTH_STRIDER));

    static {
        for (Piece piece : Piece.values())
            PIECE_TAGS.put(piece, itemTag("dragon_armor_" + piece.name().toLowerCase(Locale.ROOT)));
    }

    private DragonArmorMatcher() {}

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, DragonArmorEnchants.id(path));
    }

    /** The piece this stack is, or null if it isn't dragon armor. */
    public static @Nullable Piece pieceOf(ItemStack stack) {
        if (stack.getItem() instanceof DragonArmorItem armor && armor.dragonSlot != null)
            return switch (armor.dragonSlot) {
                case HEAD -> Piece.HEAD;
                case NECK -> Piece.NECK;
                case BODY -> Piece.BODY;
                case TAIL -> Piece.TAIL;
            };
        for (Map.Entry<Piece, TagKey<Item>> entry : PIECE_TAGS.entrySet())
            if (stack.is(entry.getValue())) return entry.getKey();
        return null;
    }

    public static ResourceKey<Enchantment> key(Ench ench) {
        return KEYS.get(ench);
    }

    /** The whitelisted enchantments in here; everything else is left out. */
    public static Map<Ench, Integer> read(ItemEnchantments enchantments) {
        Map<Ench, Integer> levels = new EnumMap<>(Ench.class);
        for (var entry : enchantments.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            for (Ench ench : Ench.values())
                if (holder.is(KEYS.get(ench))) levels.put(ench, entry.getIntValue());
        }
        return levels;
    }
}
