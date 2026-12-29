package io.github.hammerknife404.dragonarmorenchants;

import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Gets a tamed dragon's armor back from its corpse. Ice and Fire leaves it there, out of reach, and deletes it with the
 * corpse. Wild dragons keep theirs, so they can't be farmed for it.
 * <p>It stays on the corpse until it's harvested, rather than dropping at death, so it can't despawn or burn while the
 * owner is away.
 */
public final class DragonArmorHarvestHandler {
    static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private DragonArmorHarvestHandler() {}

    /** Each harvesting click by the owner takes a piece too, on top of the bones and scales. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHarvest(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        // A click usually lands on one of the dragon's body parts, which hands it on.
        Entity target = event.getTarget() instanceof PartEntity<?> part ? part.getParent() : event.getTarget();
        if (!(target instanceof DragonBaseEntity dragon) || !givesArmor(dragon) || !dragon.isModelDead()
                || !player.getUUID().equals(dragon.getOwnerUUID())) return;
        // What Ice and Fire harvests with: an empty main hand.
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty() || !player.mayBuild()) return;
        for (EquipmentSlot slot : ARMOR_SLOTS)
            if (drop(dragon, slot)) return;
    }

    /**
     * However the corpse goes (someone else harvests it, or the dragon was too young to leave one), the rest drops. So does
     * a living dragon's armor when it's killed without dying, as Ice and Fire's {@code /kill} and gorgons do it.
     */
    @SubscribeEvent
    public static void onGone(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof DragonBaseEntity dragon) || !givesArmor(dragon)) return;
        // Not when its chunk unloads.
        Entity.RemovalReason reason = dragon.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        // Discarded alive, it's still wearing its armor somewhere else: a dragon horn stores it that way.
        if (!dragon.isModelDead() && reason != Entity.RemovalReason.KILLED) return;
        for (EquipmentSlot slot : ARMOR_SLOTS) drop(dragon, slot);
    }

    private static boolean givesArmor(DragonBaseEntity dragon) {
        return !dragon.level().isClientSide && dragon.isTame() && Config.HARVEST_ARMOR.get();
    }

    private static boolean drop(DragonBaseEntity dragon, EquipmentSlot slot) {
        ItemStack stack = dragon.getItemBySlot(slot);
        if (stack.isEmpty()) return false;
        // Off the corpse first, so it can never be in both places.
        dragon.setItemSlot(slot, ItemStack.EMPTY);
        dragon.spawnAtLocation(stack, 1.0F);
        return true;
    }
}
