package io.github.hammerknife404.dragonarmorenchants;

import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Settings;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code config/dragonarmorenchants-server.toml}. Synced to clients, and read where it's used, so changes apply at once. */
public final class Config {
    public enum ThornsSlots { ALL, BODY_AND_NECK }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue THORNS_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.EnumValue<ThornsSlots> THORNS_SLOTS;
    public static final ModConfigSpec.DoubleValue GLOBAL_XP_COST_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue METAL_TIER_DISCOUNT_ENABLED;
    public static final ModConfigSpec.BooleanValue DROP_ARMOR_ON_DEATH;
    public static final ModConfigSpec.IntValue SPECIALIZED_PROTECTION_DISCOUNT;
    public static final Map<Ench, ModConfigSpec.BooleanValue> ENABLED = new EnumMap<>(Ench.class);

    private static final double METAL_TIER_DISCOUNT = 0.75;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        THORNS_DAMAGE_MULTIPLIER = b
                .comment("Thorns damage from dragon armor, as a share of vanilla's. 0 turns the damage off.")
                .translation(tr("thorns_damage_multiplier"))
                .defineInRange("thorns_damage_multiplier", 0.5, 0.0, 2.0);
        THORNS_SLOTS = b
                .comment("Which pieces Thorns goes on and works on.")
                .translation(tr("thorns_slots"))
                .defineEnum("thorns_slots", ThornsSlots.ALL);
        GLOBAL_XP_COST_MULTIPLIER = b
                .comment("Scales every cost. A fully enchanted piece costs 39 levels at 1.0.",
                        "Above that, one book holding everything can reach 40 levels: vanilla's \"Too Expensive!\".")
                .translation(tr("global_xp_cost_multiplier"))
                .defineInRange("global_xp_cost_multiplier", 1.0, 0.0, 10.0);
        METAL_TIER_DISCOUNT_ENABLED = b
                .comment("Copper, iron, silver and gold dragon armor costs 0.75x: about 29 levels for a full piece.",
                        "The items are in the tag dragonarmorenchants:discounted_metals.")
                .translation(tr("metal_tier_discount_enabled"))
                .define("metal_tier_discount_enabled", false);
        SPECIALIZED_PROTECTION_DISCOUNT = b
                .comment("Levels off each rank of Fire, Blast and Projectile Protection. A rank never goes below 1.")
                .translation(tr("specialized_protection_discount"))
                .defineInRange("specialized_protection_discount", 0, 0, 4);

        DROP_ARMOR_ON_DEATH = b
                .comment("Tamed dragons drop their armor when they die. Off, it's lost with the corpse, as Ice and Fire has it.")
                .translation(tr("drop_armor_on_death"))
                .define("drop_armor_on_death", true);

        b.comment("Which enchantments dragon armor takes. One that's off can't be added, and does nothing on armor",
                        "that already has it (Respiration and Depth Strider: once the armor is next put on).")
                .translation(tr("enabled_enchantments")).push("enabled_enchantments");
        for (Ench ench : Ench.values()) {
            String name = ench.name().toLowerCase(Locale.ROOT);
            ENABLED.put(ench, b.translation("enchantment.minecraft." + name).define(name, true));
        }
        b.pop();
        SPEC = b.build();
    }

    private Config() {}

    private static String tr(String key) {
        return DragonArmorEnchants.MOD_ID + ".configuration." + key;
    }

    /** False outside a world, where a client may still look at an item. */
    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static Settings rules(boolean discountedMetal) {
        Set<Ench> enabled = EnumSet.noneOf(Ench.class);
        ENABLED.forEach((ench, value) -> {
            if (value.get()) enabled.add(ench);
        });
        double scale = GLOBAL_XP_COST_MULTIPLIER.get();
        if (discountedMetal && METAL_TIER_DISCOUNT_ENABLED.get()) scale *= METAL_TIER_DISCOUNT;
        return new Settings(enabled, THORNS_SLOTS.get() == ThornsSlots.BODY_AND_NECK, scale,
                SPECIALIZED_PROTECTION_DISCOUNT.get());
    }
}
