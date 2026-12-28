package io.github.hammerknife404.dragonarmorenchants;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client-only entry point: the Config button in the mods list. Never loaded on a dedicated server. */
@Mod(value = DragonArmorEnchants.MOD_ID, dist = Dist.CLIENT)
public final class DragonArmorEnchantsClient {
    public DragonArmorEnchantsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
