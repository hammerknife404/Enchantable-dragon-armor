package io.github.hammerknife404.dragonarmorenchants;

import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.iceandfire.entity.IceDragonEntity;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Settings;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * What the enchantments do on a dragon, where the game doesn't already do it.
 * <p>Ice and Fire's {@link DragonBaseEntity#getItemBySlot} answers HEAD, CHEST, LEGS and FEET with the head, neck, body
 * and tail armor, so vanilla's own enchantment code sees it: the Protections, Respiration and Depth Strider's attribute
 * work once the armor carries them. <b>Don't apply them again here</b>, or they count twice. That leaves:
 * <ul>
 * <li>the config switches;
 * <li>Thorns, which vanilla skips when the hit lands on a dragon's body part or comes from a plain {@code hurt} call,
 * and so nearly always: we take it over;
 * <li>Depth Strider on ice dragons, whose own swimming never reads the attribute.
 * </ul>
 */
public final class DragonArmorCombatHandler {
    /** Damage that never sets off Thorns, for not being a blow: magic, explosions, breath, and Thorns itself. */
    public static final TagKey<DamageType> NO_THORNS =
            TagKey.create(Registries.DAMAGE_TYPE, DragonArmorEnchants.id("no_thorns"));
    public static final ResourceLocation SWIM_SPEED = DragonArmorEnchants.id("depth_strider_swim_speed");

    private static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private DragonArmorCombatHandler() {}

    /** Vanilla asks here for a stack's levels in play: hide what the config turns off, and Thorns, which is ours. */
    @SubscribeEvent
    public static void onEnchantmentLevel(GetEnchantmentLevelEvent event) {
        Piece piece = DragonArmorMatcher.pieceOf(event.getStack());
        if (piece == null || !Config.isLoaded()) return;
        Settings settings = Config.rules(false);
        for (Ench ench : Ench.values())
            if (ench == Ench.THORNS || !settings.enabled().contains(ench))
                event.getHolder(DragonArmorMatcher.key(ench)).ifPresent(holder -> event.getEnchantments().set(holder, 0));
    }

    /** Thorns: each piece rolls vanilla's own effect (its chance and damage, datapack changes included). */
    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        DamageSource source = event.getSource();
        if (!(event.getEntity() instanceof DragonBaseEntity dragon) || !(dragon.level() instanceof ServerLevel level)) return;
        if (event.getNewDamage() <= 0 || source.is(NO_THORNS) || Config.THORNS_DAMAGE_MULTIPLIER.get() <= 0) return;
        // The one landing the hit, not whoever shot the arrow.
        if (!(source.getDirectEntity() instanceof LivingEntity attacker) || attacker != source.getEntity()) return;

        Settings settings = Config.rules(false);
        Holder<Enchantment> thorns = level.registryAccess().holderOrThrow(DragonArmorMatcher.key(Ench.THORNS));
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = dragon.getItemBySlot(slot);
            Piece piece = DragonArmorMatcher.pieceOf(stack);
            if (piece == null || !settings.allows(piece, Ench.THORNS)) continue;
            // The stored level: onEnchantmentLevel hides it from the usual lookups.
            int thornsLevel = stack.getTagEnchantments().getLevel(thorns);
            if (thornsLevel > 0)
                thorns.value().doPostAttack(level, thornsLevel, new EnchantedItemInUse(stack, slot, dragon),
                        EnchantmentTarget.VICTIM, dragon, source);
        }
    }

    @SubscribeEvent
    public static void onThornsHit(LivingIncomingDamageEvent event) {
        if (event.getSource().is(DamageTypes.THORNS) && event.getSource().getEntity() instanceof DragonBaseEntity)
            event.setAmount((float) (event.getAmount() * Config.THORNS_DAMAGE_MULTIPLIER.get()));
    }

    /**
     * An ice dragon swims on its movement speed alone, so Depth Strider raises that while it swims: by half the
     * attribute, as vanilla halves it for anything not touching the bottom. The attribute syncs, so a rider's client,
     * which steers, has it too.
     */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof IceDragonEntity dragon) || dragon.level().isClientSide) return;
        AttributeInstance speed = dragon.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        // A ridden dragon taking off from the water flies on the same speed. One on its own only swims, even while Ice and
        // Fire has it "hovering" in the water to climb out.
        boolean swimming = dragon.isInWater()
                && (dragon.getControllingPassenger() == null || !dragon.isFlying() && !dragon.isHovering());
        double boost = swimming ? dragon.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY) / 2 : 0;
        AttributeModifier current = speed.getModifier(SWIM_SPEED);
        if (boost == (current == null ? 0 : current.amount())) return;
        if (boost > 0)
            speed.addOrUpdateTransientModifier(
                    new AttributeModifier(SWIM_SPEED, boost, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else speed.removeModifier(SWIM_SPEED);
    }
}
