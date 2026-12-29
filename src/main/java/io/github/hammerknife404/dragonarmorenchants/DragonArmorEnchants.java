package io.github.hammerknife404.dragonarmorenchants;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(DragonArmorEnchants.MOD_ID)
public final class DragonArmorEnchants {
    public static final String MOD_ID = "dragonarmorenchants";

    public DragonArmorEnchants(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        NeoForge.EVENT_BUS.register(DragonArmorAnvilHandler.class);
        NeoForge.EVENT_BUS.register(DragonArmorCombatHandler.class);
        NeoForge.EVENT_BUS.register(DragonArmorHarvestHandler.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
