package io.github.hammerknife404.dragonarmorenchants;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * What each piece of dragon armor takes and what it costs. No game classes, so it runs in plain unit tests.
 * <p>Every maxed piece costs 39 levels, the most a vanilla anvil allows. Costs are cumulative per enchantment
 * and upgrades pay the difference, so the order books go on never changes the total.
 */
public final class EnchantRules {
    private EnchantRules() {}

    public enum Piece {
        HEAD, NECK, BODY, TAIL;

        /** Head and tail take a third enchantment, so their Protection and Thorns are cheaper. */
        boolean hasUtilitySlot() {
            return this == HEAD || this == TAIL;
        }
    }

    public enum Ench {
        PROTECTION(4), FIRE_PROTECTION(4), BLAST_PROTECTION(4), PROJECTILE_PROTECTION(4),
        THORNS(3), RESPIRATION(3), DEPTH_STRIDER(3);

        public final int maxLevel;

        Ench(int maxLevel) {
            this.maxLevel = maxLevel;
        }

        public boolean isProtection() {
            return this.ordinal() <= PROJECTILE_PROTECTION.ordinal();
        }

        public boolean isSpecializedProtection() {
            return this.isProtection() && this != PROTECTION;
        }

        /** Whether the design puts this enchantment on that piece at all, whatever the config says. */
        public boolean fits(Piece piece) {
            return switch (this) {
                case RESPIRATION -> piece == Piece.HEAD;
                case DEPTH_STRIDER -> piece == Piece.TAIL;
                default -> true;
            };
        }
    }

    /**
     * The config, as the rules need it.
     *
     * @param scale               multiplies every cost
     * @param specializedDiscount levels off each rank of Fire, Blast and Projectile Protection
     */
    public record Settings(Set<Ench> enabled, boolean thornsOnNeckAndBodyOnly, double scale, int specializedDiscount) {
        public static final Settings DEFAULT = new Settings(Set.of(Ench.values()), false, 1.0, 0);

        public boolean allows(Piece piece, Ench ench) {
            return this.enabled.contains(ench) && ench.fits(piece)
                    && !(ench == Ench.THORNS && this.thornsOnNeckAndBodyOnly && piece.hasUtilitySlot());
        }
    }

    /** What a book does to a piece: the enchantments it adds or raises, at their new levels, and the levels charged. */
    public record Infusion(Map<Ench, Integer> changes, int cost) {}

    /** The total levels sunk into an enchantment at this rank. */
    public static int cost(Piece piece, Ench ench, int level, Settings settings) {
        if (level <= 0) return 0;
        int base;
        if (ench.isProtection()) {
            int perRank = piece.hasUtilitySlot() ? 3 : 5;
            if (ench.isSpecializedProtection()) perRank = Math.max(1, perRank - settings.specializedDiscount());
            base = perRank * level;
        } else if (ench == Ench.THORNS) {
            base = piece.hasUtilitySlot() ? 5 * level : 6 * level + 1;
        } else {
            base = 4 * level;
        }
        return (int) Math.round(base * settings.scale());
    }

    /**
     * Applies a book's enchantments to a piece. Anything the piece can't take, already has at that rank or higher, or
     * that clashes with a Protection already there is skipped and not charged for.
     *
     * @return the changes, or null if the book does nothing for this piece
     */
    public static Infusion infuse(Piece piece, Map<Ench, Integer> armor, Map<Ench, Integer> book, Settings settings) {
        Map<Ench, Integer> changes = new EnumMap<>(Ench.class);
        Ench protection = null;
        for (Ench ench : armor.keySet())
            if (ench.isProtection()) protection = ench;

        int cost = 0;
        // Always in enum order, so the client and the server agree on a book that holds two Protections.
        for (Ench ench : Ench.values()) {
            int oldLevel = armor.getOrDefault(ench, 0);
            int newLevel = Math.min(book.getOrDefault(ench, 0), ench.maxLevel);
            if (newLevel <= oldLevel || !settings.allows(piece, ench)) continue;
            if (ench.isProtection()) {
                if (protection != null && protection != ench) continue;
                protection = ench;
            }
            changes.put(ench, newLevel);
            cost += cost(piece, ench, newLevel, settings) - cost(piece, ench, oldLevel, settings);
        }
        // An anvil won't hand over a result that costs nothing.
        return changes.isEmpty() ? null : new Infusion(changes, Math.max(1, cost));
    }
}
