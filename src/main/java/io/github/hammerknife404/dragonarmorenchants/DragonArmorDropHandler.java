package io.github.hammerknife404.dragonarmorenchants;

import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * A tamed dragon's armor drops when it dies. Ice and Fire leaves it on the corpse, out of reach, and deletes it with the
 * corpse. Wild dragons keep theirs, so they can't be farmed for it.
 * <p>Looks for a corpse still wearing armor rather than for the death, so it also frees the armor of dragons that died
 * before this was installed or turned on.
 */
public final class DragonArmorDropHandler {
    static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private DragonArmorDropHandler() {}

    /** After the tick, which also comes for a dragon too young to leave a corpse: it's removed during its first dead tick. */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof DragonBaseEntity dragon) || dragon.level().isClientSide) return;
        if (!dragon.isModelDead() || !dragon.isTame() || !Config.DROP_ARMOR_ON_DEATH.get()) return;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = dragon.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            // Off the corpse first, so it can never be in both places.
            dragon.setItemSlot(slot, ItemStack.EMPTY);
            dragon.spawnAtLocation(stack, 1.0F);
        }
    }
}
