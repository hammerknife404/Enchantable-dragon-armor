package io.github.hammerknife404.dragonarmorenchants.gametest;

import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.iceandfire.entity.DragonPartEntity;
import com.iafenvoy.iceandfire.item.DragonArmorItem;
import com.iafenvoy.iceandfire.registry.IafDamageTypes;
import com.iafenvoy.iceandfire.registry.IafEntities;
import com.iafenvoy.iceandfire.registry.IafItems;
import io.github.hammerknife404.dragonarmorenchants.Config;
import io.github.hammerknife404.dragonarmorenchants.DragonArmorCombatHandler;
import io.github.hammerknife404.dragonarmorenchants.DragonArmorMatcher;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The parts that need the game and Ice and Fire itself: {@code ./gradlew runGameTestServer}. */
@GameTestHolder("dragonarmorenchants_gametest")
@PrefixGameTestTemplate(false)
public final class DragonArmorGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos CENTER = new BlockPos(12, 2, 12);
    private static final EquipmentSlot[] SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // --- helpers ---

    private record Lvl(ResourceKey<Enchantment> key, int level) {}

    private static Lvl lvl(ResourceKey<Enchantment> key, int level) {
        return new Lvl(key, level);
    }

    private static Holder<Enchantment> holder(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().holderOrThrow(key);
    }

    private static ItemStack book(GameTestHelper helper, Lvl... enchantments) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        for (Lvl e : enchantments)
            book.enchant(holder(helper, e.key), e.level);
        return book;
    }

    private static ItemStack enchanted(GameTestHelper helper, Item item, Lvl... enchantments) {
        ItemStack stack = new ItemStack(item);
        for (Lvl e : enchantments) stack.enchant(holder(helper, e.key), e.level);
        return stack;
    }

    private static List<Item> goldSet() {
        return List.of(IafItems.DRAGONARMOR_GOLD_HEAD.get(), IafItems.DRAGONARMOR_GOLD_NECK.get(),
                IafItems.DRAGONARMOR_GOLD_BODY.get(), IafItems.DRAGONARMOR_GOLD_TAIL.get());
    }

    private static void wearSet(GameTestHelper helper, DragonBaseEntity dragon, Lvl... enchantments) {
        for (int i = 0; i < 4; i++) dragon.setItemSlot(SLOTS[i], enchanted(helper, goldSet().get(i), enchantments));
    }

    private static <T extends DragonBaseEntity> T dragon(GameTestHelper helper, EntityType<T> type, BlockPos pos) {
        T dragon = helper.spawn(type, pos);
        dragon.setNoAi(true);
        return dragon;
    }

    private static void assertClose(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 0.01, what + ": expected " + expected + ", got " + actual);
    }

    /** The health one hit takes, on a dragon back at full health. */
    private static float hit(LivingEntity target, DamageSource source, float amount) {
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime = 0;
        target.hurt(source, amount);
        return target.getMaxHealth() - target.getHealth();
    }

    private static <T> void with(ModConfigSpec.ConfigValue<T> config, T value, Runnable test) {
        T before = config.get();
        config.set(value);
        try {
            test.run();
        } finally {
            config.set(before);
        }
    }

    /** One player at one anvil. */
    private static final class Anvil {
        final GameTestHelper helper;
        final Player player;
        final AnvilMenu menu;

        Anvil(GameTestHelper helper, GameType mode) {
            this.helper = helper;
            this.player = helper.makeMockPlayer(mode);
            helper.setBlock(CENTER, Blocks.ANVIL);
            this.menu = new AnvilMenu(0, this.player.getInventory(),
                    ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(CENTER)));
        }

        ItemStack preview(ItemStack left, ItemStack right) {
            this.menu.getSlot(AnvilMenu.INPUT_SLOT).set(left);
            this.menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(right);
            return this.menu.getSlot(AnvilMenu.RESULT_SLOT).getItem();
        }

        /** Takes the result with exactly the levels asked for, and returns it. */
        ItemStack take(ItemStack left, ItemStack right, int levels) {
            ItemStack result = this.preview(left, right).copy();
            this.helper.assertFalse(result.isEmpty(), "no result for " + left + " + " + right.getTagEnchantments());
            this.helper.assertValueEqual(this.menu.getCost(), levels, "cost of " + left);
            this.player.experienceLevel = levels - 1;
            this.helper.assertFalse(this.menu.getSlot(AnvilMenu.RESULT_SLOT).mayPickup(this.player), "taken a level short");
            this.player.experienceLevel = levels;
            this.helper.assertTrue(this.menu.getSlot(AnvilMenu.RESULT_SLOT).mayPickup(this.player), "can't be taken");
            this.menu.getSlot(AnvilMenu.RESULT_SLOT).onTake(this.player, result);
            this.helper.assertValueEqual(this.player.experienceLevel, 0, "levels left");
            this.helper.assertTrue(this.menu.getSlot(0).getItem().isEmpty() && this.menu.getSlot(1).getItem().isEmpty(),
                    "inputs used up");
            this.helper.setBlock(CENTER, Blocks.ANVIL); // it may have worn
            return result;
        }

        void rejects(ItemStack left, ItemStack right, String what) {
            this.helper.assertTrue(this.preview(left, right).isEmpty(), what + " should be rejected");
        }
    }

    private static Lvl[] maxedFor(Piece piece) {
        List<Lvl> all = new ArrayList<>(List.of(lvl(Enchantments.PROTECTION, 4), lvl(Enchantments.THORNS, 3)));
        if (piece == Piece.HEAD) all.add(lvl(Enchantments.RESPIRATION, 3));
        if (piece == Piece.TAIL) all.add(lvl(Enchantments.DEPTH_STRIDER, 3));
        return all.toArray(Lvl[]::new);
    }

    // --- anvil ---

    /** Every dragon armor item in the game (an addon's too, when one is loaded): 39 levels as one book or several. */
    @GameTest(template = EMPTY)
    public static void everyDragonArmorMaxesAt39(GameTestHelper helper) {
        Anvil anvil = new Anvil(helper, GameType.SURVIVAL);
        int seen = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof DragonArmorItem)) continue;
            seen++;
            Piece piece = DragonArmorMatcher.pieceOf(new ItemStack(item));
            Lvl[] all = maxedFor(piece);
            ItemStack whole = anvil.take(new ItemStack(item), book(helper, all), 39);

            ItemStack stepped = new ItemStack(item);
            int left = 39;
            for (Lvl e : all) {
                ItemStack in = book(helper, e);
                anvil.preview(stepped.copy(), in.copy());
                int cost = anvil.menu.getCost();
                stepped = anvil.take(stepped, in, cost);
                left -= cost;
            }
            helper.assertValueEqual(left, 0, "39 less the separate books, for " + item);
            helper.assertTrue(ItemStack.isSameItemSameComponents(whole, stepped), item + " differs by order");
            helper.assertValueEqual(whole.getOrDefault(DataComponents.REPAIR_COST, 0), 0, "prior work");
            for (Lvl e : all)
                helper.assertValueEqual(whole.getTagEnchantments().getLevel(holder(helper, e.key)), e.level, e.key + " on " + item);
        }
        helper.assertTrue(seen >= 36, "only " + seen + " dragon armor items");
        System.out.println("[gametest] anvil checked " + seen + " dragon armor items");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void upgradesAndRenames(GameTestHelper helper) {
        Anvil anvil = new Anvil(helper, GameType.SURVIVAL);
        ItemStack neck = anvil.take(new ItemStack(IafItems.DRAGONARMOR_COPPER_NECK.get()), book(helper, lvl(Enchantments.THORNS, 1)), 7);
        neck = anvil.take(neck, book(helper, lvl(Enchantments.THORNS, 3)), 12);

        // Prior work on the armor or the book is ignored.
        ItemStack worked = new ItemStack(IafItems.DRAGONARMOR_COPPER_NECK.get());
        worked.set(DataComponents.REPAIR_COST, 31);
        ItemStack workedBook = book(helper, lvl(Enchantments.PROTECTION, 4));
        workedBook.set(DataComponents.REPAIR_COST, 31);
        anvil.take(worked, workedBook, 20);

        // A full book and a new name still fit in 39.
        anvil.menu.setItemName("Sir Scales");
        ItemStack named = anvil.take(new ItemStack(IafItems.DRAGONARMOR_COPPER_HEAD.get()), book(helper, maxedFor(Piece.HEAD)), 39);
        helper.assertValueEqual(named.getHoverName().getString(), "Sir Scales", "name");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void badBooksAreRejected(GameTestHelper helper) {
        for (GameType mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
            Anvil anvil = new Anvil(helper, mode);
            Supplier<ItemStack> body = () -> new ItemStack(IafItems.DRAGONARMOR_DRAGONSTEEL_ICE_BODY.get());
            for (ResourceKey<Enchantment> key : List.of(Enchantments.MENDING, Enchantments.UNBREAKING, Enchantments.SHARPNESS,
                    Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE, Enchantments.RESPIRATION, Enchantments.DEPTH_STRIDER)) {
                // A good book first: its result must not linger.
                helper.assertFalse(anvil.preview(body.get(), book(helper, lvl(Enchantments.THORNS, 1))).isEmpty(), "good book");
                anvil.rejects(body.get(), book(helper, lvl(key, 1)), key + " in " + mode);
            }
            anvil.rejects(enchanted(helper, body.get().getItem(), lvl(Enchantments.PROTECTION, 1)),
                    book(helper, lvl(Enchantments.FIRE_PROTECTION, 4)), "a second Protection");
            anvil.rejects(body.get().copyWithCount(2), book(helper, lvl(Enchantments.THORNS, 1)), "a stack of armor");
            anvil.rejects(body.get(), body.get(), "two pieces");
            // The good half of a mixed book goes on, alone.
            ItemStack mixed = anvil.preview(body.get(), book(helper, lvl(Enchantments.THORNS, 1), lvl(Enchantments.MENDING, 1)));
            helper.assertValueEqual(mixed.getTagEnchantments().size(), 1, "enchantments from a mixed book");
        }
        // Other items keep vanilla's rules.
        Anvil anvil = new Anvil(helper, GameType.SURVIVAL);
        helper.assertFalse(anvil.preview(new ItemStack(Items.DIAMOND_HELMET), book(helper, lvl(Enchantments.MENDING, 1))).isEmpty(),
                "Mending on a diamond helmet");
        helper.succeed();
    }

    // --- on a dragon ---

    @GameTest(template = EMPTY)
    public static void protectionCountsOnce(GameTestHelper helper) {
        DragonBaseEntity dragon = dragon(helper, IafEntities.ICE_DRAGON.get(), CENTER);
        DamageSources sources = helper.getLevel().damageSources();
        assertClose(helper, 10, hit(dragon, sources.magic(), 10), "bare, magic");

        wearSet(helper, dragon, lvl(Enchantments.PROTECTION, 4)); // 16 EPF
        assertClose(helper, 3.6, hit(dragon, sources.magic(), 10), "Protection IV x4, magic");
        assertClose(helper, 3.6, hit(dragon, sources.wither(), 10), "Protection IV x4, wither");
        assertClose(helper, 10, hit(dragon, sources.sonicBoom(dragon), 10), "sonic boom bypasses enchantments");
        with(Config.ENABLED.get(Ench.PROTECTION), false,
                () -> assertClose(helper, 10, hit(dragon, sources.magic(), 10), "Protection turned off"));

        wearSet(helper, dragon, lvl(Enchantments.FIRE_PROTECTION, 4)); // 32 EPF, capped at 20
        assertClose(helper, 2, hit(dragon, sources.onFire(), 10), "Fire Protection IV x4, fire");
        assertClose(helper, 10, hit(dragon, sources.magic(), 10), "Fire Protection IV x4, magic");
        helper.succeed();
    }

    /** Most and total Thorns damage a golem takes over many hits it lands, each on a rested dragon. */
    private static float[] thorns(DragonBaseEntity dragon, IronGolem golem, Runnable attack) {
        float most = 0, total = 0;
        for (int i = 0; i < 300; i++) {
            dragon.setHealth(dragon.getMaxHealth());
            golem.setHealth(golem.getMaxHealth());
            dragon.invulnerableTime = golem.invulnerableTime = 0;
            attack.run();
            float taken = golem.getMaxHealth() - golem.getHealth();
            most = Math.max(most, taken);
            total += taken;
        }
        return new float[] {most, total};
    }

    @GameTest(template = EMPTY)
    public static void thornsHitsBack(GameTestHelper helper) {
        DragonBaseEntity dragon = dragon(helper, IafEntities.FIRE_DRAGON.get(), CENTER);
        IronGolem golem = helper.spawn(EntityType.IRON_GOLEM, CENTER.offset(6, 0, 6));
        golem.setNoAi(true);
        DamageSources sources = helper.getLevel().damageSources();
        DamageSource melee = sources.mobAttack(golem);
        Runnable bodyHit = () -> dragon.hurt(melee, 4);
        Runnable partHit = () -> dragon.getParts()[0].hurt(melee, 4);

        wearSet(helper, dragon, lvl(Enchantments.PROTECTION, 1));
        helper.assertValueEqual(thorns(dragon, golem, bodyHit)[1], 0F, "Thorns damage without Thorns");

        wearSet(helper, dragon, lvl(Enchantments.THORNS, 3));
        for (Runnable attack : List.of(bodyHit, partHit)) {
            float[] result = thorns(dragon, golem, attack);
            System.out.printf("[gametest] thorns x0.5: most %.2f, average %.2f a hit%n", result[0], result[1] / 300);
            helper.assertTrue(result[0] > 2 && result[0] <= 2.5F, "half of vanilla's 1-5, got at most " + result[0]);
        }
        with(Config.THORNS_DAMAGE_MULTIPLIER, 1.0, () -> {
            float most = thorns(dragon, golem, bodyHit)[0];
            helper.assertTrue(most > 4 && most <= 5, "all of vanilla's 1-5, got at most " + most);
        });
        with(Config.THORNS_DAMAGE_MULTIPLIER, 0.0,
                () -> helper.assertValueEqual(thorns(dragon, golem, bodyHit)[1], 0F, "Thorns damage at 0"));
        with(Config.ENABLED.get(Ench.THORNS), false,
                () -> helper.assertValueEqual(thorns(dragon, golem, bodyHit)[1], 0F, "Thorns damage turned off"));

        // Vanilla's own roll, after its melee hits, must not come on top.
        helper.assertValueEqual(thorns(dragon, golem,
                () -> EnchantmentHelper.doPostAttackEffects(helper.getLevel(), dragon, melee))[1], 0F, "vanilla's Thorns too");
        Arrow arrow = new Arrow(helper.getLevel(), golem, new ItemStack(Items.ARROW), null);
        for (DamageSource ranged : List.of(sources.arrow(arrow, golem), sources.indirectMagic(golem, golem),
                IafDamageTypes.causeDragonIceDamage(golem)))
            helper.assertValueEqual(thorns(dragon, golem, () -> dragon.hurt(ranged, 4))[1], 0F, "Thorns against " + ranged);

        // Head and tail only, with Thorns kept to the body and neck.
        dragon.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        dragon.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        with(Config.THORNS_SLOTS, Config.ThornsSlots.BODY_AND_NECK,
                () -> helper.assertValueEqual(thorns(dragon, golem, bodyHit)[1], 0F, "Thorns on head and tail"));
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void thornsDoesNotLoop(GameTestHelper helper) {
        DragonBaseEntity a = dragon(helper, IafEntities.FIRE_DRAGON.get(), CENTER.offset(-6, 0, -6));
        DragonBaseEntity b = dragon(helper, IafEntities.LIGHTNING_DRAGON.get(), CENTER.offset(6, 0, 6));
        wearSet(helper, a, lvl(Enchantments.THORNS, 3));
        wearSet(helper, b, lvl(Enchantments.THORNS, 3));
        DamageSources sources = helper.getLevel().damageSources();
        for (int i = 0; i < 100; i++) {
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            a.invulnerableTime = b.invulnerableTime = 0;
            a.hurt(sources.mobAttack(b), 0.5F);
            helper.assertTrue(a.getMaxHealth() - a.getHealth() <= 0.5F, "Thorns came back to the dragon wearing it");
        }
        helper.succeed();
    }

    private static void pool(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(22, 8, 22))) {
            boolean wall = pos.getX() == 1 || pos.getX() == 22 || pos.getZ() == 1 || pos.getZ() == 22 || pos.getY() == 1;
            helper.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void respirationSavesAir(GameTestHelper helper) {
        pool(helper);
        DragonBaseEntity bare = dragon(helper, IafEntities.FIRE_DRAGON.get(), new BlockPos(6, 3, 6));
        DragonBaseEntity masked = dragon(helper, IafEntities.FIRE_DRAGON.get(), new BlockPos(17, 3, 17));
        bare.setNoGravity(true);
        masked.setNoGravity(true);
        masked.setItemSlot(EquipmentSlot.HEAD, enchanted(helper, IafItems.DRAGONARMOR_IRON_HEAD.get(), lvl(Enchantments.RESPIRATION, 3)));
        helper.runAfterDelay(100, () -> {
            int bareUsed = bare.getMaxAirSupply() - bare.getAirSupply();
            int maskedUsed = masked.getMaxAirSupply() - masked.getAirSupply();
            System.out.println("[gametest] air used in 100 ticks: " + bareUsed + " bare, " + maskedUsed + " with Respiration III");
            assertClose(helper, 3, masked.getAttributeValue(Attributes.OXYGEN_BONUS), "oxygen bonus");
            helper.assertTrue(bareUsed > 80, "a fire dragon should be drowning, used " + bareUsed);
            helper.assertTrue(maskedUsed < bareUsed / 2, "Respiration III used " + maskedUsed);
            helper.succeed();
        });
    }

    /** How far 10 ticks of swimming take a dragon. */
    private static double swim(DragonBaseEntity dragon) {
        dragon.setNoAi(false);
        dragon.setDeltaMovement(Vec3.ZERO);
        Vec3 from = dragon.position();
        for (int i = 0; i < 10; i++) {
            dragon.setSpeed((float) dragon.getAttributeValue(Attributes.MOVEMENT_SPEED));
            dragon.travel(new Vec3(0, 0, 1));
        }
        double moved = dragon.position().subtract(from).horizontalDistance();
        dragon.setPos(from);
        dragon.setNoAi(true);
        return moved;
    }

    private static void depthStrider(GameTestHelper helper, EntityType<? extends DragonBaseEntity> type, boolean ice) {
        pool(helper);
        DragonBaseEntity dragon = dragon(helper, type, new BlockPos(12, 4, 12));
        dragon.setNoGravity(true);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(dragon.isInWater(), "in the water");
            double bare = swim(dragon);
            dragon.setItemSlot(EquipmentSlot.FEET, enchanted(helper, IafItems.DRAGONARMOR_IRON_TAIL.get(), lvl(Enchantments.DEPTH_STRIDER, 3)));
            helper.runAfterDelay(5, () -> {
                double strider = swim(dragon);
                System.out.printf("[gametest] %s swims %.2f bare, %.2f with Depth Strider III%n", type.toShortString(), bare, strider);
                assertClose(helper, 1, dragon.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY), "water efficiency");
                helper.assertTrue(strider > bare * 1.3, "no faster: " + bare + " to " + strider);
                helper.assertValueEqual(dragon.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(DragonArmorCombatHandler.SWIM_SPEED),
                        ice, "own swim speed modifier");
                dragon.setPos(helper.absoluteVec(new Vec3(12, 10, 12)));
                helper.runAfterDelay(5, () -> {
                    helper.assertFalse(dragon.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(DragonArmorCombatHandler.SWIM_SPEED),
                            "still boosted out of the water");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY)
    public static void depthStriderOnAFireDragon(GameTestHelper helper) {
        depthStrider(helper, IafEntities.FIRE_DRAGON.get(), false);
    }

    @GameTest(template = EMPTY)
    public static void depthStriderOnAnIceDragon(GameTestHelper helper) {
        depthStrider(helper, IafEntities.ICE_DRAGON.get(), true);
    }

    /** The server's half of riding: the boost a rider's client is sent, while swimming and not once flying. */
    @GameTest(template = EMPTY)
    public static void depthStriderOnARiddenIceDragon(GameTestHelper helper) {
        pool(helper);
        DragonBaseEntity dragon = dragon(helper, IafEntities.ICE_DRAGON.get(), new BlockPos(12, 4, 12));
        dragon.setNoGravity(true);
        dragon.setItemSlot(EquipmentSlot.FEET, enchanted(helper, IafItems.DRAGONARMOR_IRON_TAIL.get(), lvl(Enchantments.DEPTH_STRIDER, 3)));
        Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.tame(rider);
        helper.assertTrue(rider.startRiding(dragon, true) && dragon.getControllingPassenger() == rider, "riding");
        helper.runAfterDelay(5, () -> {
            helper.assertFalse(dragon.isHovering() || dragon.isFlying(), "a ridden dragon should swim");
            assertClose(helper, 1.5, dragon.getAttributeValue(Attributes.MOVEMENT_SPEED) / dragon.getAttributeBaseValue(Attributes.MOVEMENT_SPEED),
                    "speed while swimming");
            // Asked at once: a tick later, Ice and Fire has grounded a dragon in the water.
            dragon.setFlying(true);
            DragonArmorCombatHandler.onTick(new EntityTickEvent.Post(dragon));
            helper.assertFalse(dragon.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(DragonArmorCombatHandler.SWIM_SPEED),
                    "boosted in flight");
            rider.stopRiding();
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void enchantmentsSurviveASave(GameTestHelper helper) {
        DragonBaseEntity dragon = dragon(helper, IafEntities.ICE_DRAGON.get(), CENTER);
        wearSet(helper, dragon, lvl(Enchantments.PROTECTION, 4), lvl(Enchantments.THORNS, 2));
        CompoundTag tag = dragon.saveWithoutId(new CompoundTag());
        DragonBaseEntity loaded = IafEntities.ICE_DRAGON.get().create(helper.getLevel());
        loaded.load(tag);
        for (EquipmentSlot slot : SLOTS)
            helper.assertTrue(ItemStack.matches(dragon.getItemBySlot(slot), loaded.getItemBySlot(slot)), slot + " after a reload");
        helper.succeed();
    }

    // --- armor from corpses ---

    /** A dragon in enchanted, named armor; wild if it has no owner. */
    private static DragonBaseEntity armored(GameTestHelper helper, EntityType<?> type, int age, Player owner) {
        DragonBaseEntity dragon = (DragonBaseEntity) helper.spawn(type, CENTER);
        dragon.setNoAi(true);
        dragon.setAgeInDays(age);
        if (owner != null) dragon.tame(owner);
        wearSet(helper, dragon, lvl(Enchantments.PROTECTION, 4), lvl(Enchantments.THORNS, 3));
        for (EquipmentSlot slot : SLOTS)
            dragon.getItemBySlot(slot).set(DataComponents.CUSTOM_NAME, Component.literal("Old " + slot.getName()));
        return dragon;
    }

    private static void kill(GameTestHelper helper, DragonBaseEntity dragon) {
        dragon.hurt(helper.getLevel().damageSources().generic(), 1.0E7F);
        for (int i = 0; i < 3 && !dragon.isRemoved(); i++) dragon.tick();
        helper.assertTrue(dragon.isModelDead(), "the dragon survived");
    }

    private static List<ItemStack> worn(DragonBaseEntity dragon) {
        return Arrays.stream(SLOTS).map(slot -> dragon.getItemBySlot(slot).copy()).filter(stack -> !stack.isEmpty()).toList();
    }

    /** The dragon armor lying around; it's picked up. */
    private static List<ItemStack> collectArmor(DragonBaseEntity dragon) {
        List<ItemStack> found = new ArrayList<>();
        for (ItemEntity item : dragon.level().getEntitiesOfClass(ItemEntity.class, new AABB(dragon.position(), dragon.position()).inflate(6)))
            if (item.getItem().getItem() instanceof DragonArmorItem) {
                found.add(item.getItem().copy());
                item.discard();
            }
        return found;
    }

    private static void assertSame(GameTestHelper helper, List<ItemStack> expected, List<ItemStack> dropped, String what) {
        helper.assertTrue(dropped.size() == expected.size(), what + " gave " + dropped.size() + " pieces, not " + expected.size());
        for (ItemStack stack : expected)
            helper.assertTrue(dropped.stream().anyMatch(drop -> ItemStack.matches(drop, stack)), what + " didn't give " + stack + " as it was");
    }

    /** Every kind of dragon in the game (an addon's too, when one is loaded): a piece a click, on its body or a part of it. */
    @GameTest(template = EMPTY)
    public static void ownersHarvestArmor(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        List<String> checked = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!(type.create(helper.getLevel()) instanceof DragonBaseEntity)) continue;
            String what = EntityType.getKey(type).toString();
            checked.add(what);
            for (int age : new int[] {30, 110}) {
                DragonBaseEntity dragon = armored(helper, type, age, owner);
                List<ItemStack> armor = worn(dragon);
                kill(helper, dragon);
                helper.assertTrue(collectArmor(dragon).isEmpty() && worn(dragon).size() == 4, what + " lost armor before the harvest");

                // Not a harvest, so no armor.
                owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
                owner.interactOn(dragon, InteractionHand.MAIN_HAND);
                owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                helper.assertTrue(collectArmor(dragon).isEmpty(), what + " gave armor to a stick");

                List<ItemStack> dropped = new ArrayList<>();
                for (int click = 1; click <= 4; click++) {
                    Entity target = click % 2 == 0 ? dragon : new DragonPartEntity(dragon, 0, 0, 0, 1, 1, 1);
                    int stage = dragon.getDeathStage();
                    owner.interactOn(target, InteractionHand.MAIN_HAND);
                    helper.assertTrue(dragon.getDeathStage() == stage + 1, what + " wasn't harvested by click " + click);
                    dropped.addAll(collectArmor(dragon));
                    helper.assertTrue(dropped.size() == click, what + " gave " + dropped.size() + " pieces in " + click + " clicks");
                }
                assertSame(helper, armor, dropped, what);
                for (int i = 0; i < 40 && !dragon.isRemoved(); i++) {
                    owner.interactOn(dragon, InteractionHand.MAIN_HAND);
                    if (!dragon.isRemoved()) dragon.tick();
                }
                helper.assertTrue(dragon.isRemoved(), what + "'s corpse outlasted the harvest");
                helper.assertTrue(collectArmor(dragon).isEmpty(), what + " gave armor twice");
            }
        }
        helper.assertTrue(checked.size() >= 3, "only found " + checked);
        System.out.println("[gametest] armor harvested from " + checked);
        helper.succeed();
    }

    /** Someone else's clicks take none, but what the corpse still wears at the end drops. */
    @GameTest(template = EMPTY)
    public static void armorOutlastsTheCorpse(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player other = helper.makeMockPlayer(GameType.SURVIVAL);
        other.setUUID(UUID.randomUUID());
        DragonBaseEntity dragon = armored(helper, IafEntities.ICE_DRAGON.get(), 60, owner);
        List<ItemStack> armor = worn(dragon);
        kill(helper, dragon);
        for (int i = 0; i < 40 && !dragon.isRemoved(); i++) {
            helper.assertTrue(collectArmor(dragon).isEmpty() && worn(dragon).size() == 4, "someone else's click took armor");
            other.interactOn(dragon, InteractionHand.MAIN_HAND);
            if (!dragon.isRemoved()) dragon.tick();
        }
        helper.assertTrue(dragon.isRemoved(), "the corpse outlasted the harvest");
        assertSame(helper, armor, collectArmor(dragon), "a corpse someone else harvested");

        DragonBaseEntity hatchling = armored(helper, IafEntities.ICE_DRAGON.get(), 1, owner);
        kill(helper, hatchling);
        helper.assertTrue(hatchling.isRemoved(), "a hatchling left a corpse");
        assertSame(helper, armor, collectArmor(hatchling), "a hatchling");

        DragonBaseEntity unloaded = armored(helper, IafEntities.ICE_DRAGON.get(), 60, owner);
        kill(helper, unloaded);
        unloaded.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        helper.assertTrue(collectArmor(unloaded).isEmpty() && worn(unloaded).size() == 4, "a corpse dropped its armor as its chunk unloaded");

        DragonBaseEntity alive = armored(helper, IafEntities.ICE_DRAGON.get(), 60, owner);
        alive.discard();
        helper.assertTrue(collectArmor(alive).isEmpty(), "a living dragon dropped its armor as it left");
        helper.succeed();
    }

    /** Ice and Fire's {@code /kill} removes a dragon without a death. A dragon horn keeps the armor, so none may drop. */
    @GameTest(template = EMPTY)
    public static void killedOrStoredAlive(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!(type.create(helper.getLevel()) instanceof DragonBaseEntity)) continue;
            String what = EntityType.getKey(type).toString();
            DragonBaseEntity killed = armored(helper, type, 60, owner);
            List<ItemStack> armor = worn(killed);
            killed.kill();
            helper.assertTrue(killed.isRemoved(), what + " survived /kill");
            assertSame(helper, armor, collectArmor(killed), what + " under /kill");

            DragonBaseEntity corpse = armored(helper, type, 60, owner);
            kill(helper, corpse);
            corpse.kill();
            assertSame(helper, armor, collectArmor(corpse), what + "'s corpse under /kill");

            DragonBaseEntity wild = armored(helper, type, 60, null);
            wild.kill();
            helper.assertTrue(collectArmor(wild).isEmpty(), "a wild " + what + " gave armor under /kill");
        }

        DragonBaseEntity stored = armored(helper, IafEntities.ICE_DRAGON.get(), 60, owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(IafItems.DRAGON_HORN.get()));
        owner.getMainHandItem().interactLivingEntity(owner, stored, InteractionHand.MAIN_HAND);
        if (!stored.isRemoved()) stored.discard();
        helper.assertTrue(collectArmor(stored).isEmpty(), "a stored dragon dropped its armor too");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void wildDragonsGiveNoArmor(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        DragonBaseEntity dragon = armored(helper, IafEntities.FIRE_DRAGON.get(), 60, null);
        kill(helper, dragon);
        player.interactOn(dragon, InteractionHand.MAIN_HAND);
        dragon.discard();
        helper.assertTrue(collectArmor(dragon).isEmpty(), "a wild dragon gave armor");
        helper.succeed();
    }

    /** Nothing while the config is off; a corpse saved with its armor, as before 0.2.0, gives it up once it's back on. */
    @GameTest(template = EMPTY)
    public static void oldCorpsesGiveUpTheirArmor(GameTestHelper helper) {
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        DragonBaseEntity dragon = armored(helper, IafEntities.ICE_DRAGON.get(), 60, owner);
        List<ItemStack> armor = worn(dragon);
        kill(helper, dragon);
        CompoundTag tag = dragon.saveWithoutId(new CompoundTag());
        with(Config.HARVEST_ARMOR, false, () -> {
            owner.interactOn(dragon, InteractionHand.MAIN_HAND);
            dragon.discard();
            helper.assertTrue(collectArmor(dragon).isEmpty(), "gave armor with the config off");
        });
        DragonBaseEntity corpse = IafEntities.ICE_DRAGON.get().create(helper.getLevel());
        corpse.load(tag);
        helper.getLevel().addFreshEntity(corpse);
        for (int i = 0; i < 4; i++) owner.interactOn(corpse, InteractionHand.MAIN_HAND);
        assertSame(helper, armor, collectArmor(corpse), "an old corpse");
        corpse.discard();
        helper.succeed();
    }
}
