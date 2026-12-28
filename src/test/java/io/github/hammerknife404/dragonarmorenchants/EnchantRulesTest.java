package io.github.hammerknife404.dragonarmorenchants;

import static io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench.*;
import static io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Ench;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Infusion;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Piece;
import io.github.hammerknife404.dragonarmorenchants.EnchantRules.Settings;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class EnchantRulesTest {
    private static final Settings DEFAULT = Settings.DEFAULT;

    /** A full book for a piece, with one Protection. */
    private static Map<Ench, Integer> maxed(Piece piece, Ench protection) {
        Map<Ench, Integer> book = new EnumMap<>(Ench.class);
        for (Ench ench : Ench.values())
            if (ench.fits(piece) && (!ench.isProtection() || ench == protection)) book.put(ench, ench.maxLevel);
        return book;
    }

    /** Puts books on bare armor one after another. */
    private static int total(Piece piece, List<Map<Ench, Integer>> books, Settings settings) {
        Map<Ench, Integer> armor = new EnumMap<>(Ench.class);
        int total = 0;
        for (Map<Ench, Integer> book : books) {
            Infusion infusion = EnchantRules.infuse(piece, armor, book, settings);
            assertNotNull(infusion, piece + " takes " + book);
            armor.putAll(infusion.changes());
            total += infusion.cost();
        }
        return total;
    }

    private static <T> List<List<T>> permutations(List<T> items) {
        if (items.isEmpty()) return List.of(List.of());
        List<List<T>> all = new ArrayList<>();
        for (T first : items) {
            List<T> rest = new ArrayList<>(items);
            rest.remove(first);
            for (List<T> tail : permutations(rest)) {
                List<T> one = new ArrayList<>(List.of(first));
                one.addAll(tail);
                all.add(one);
            }
        }
        return all;
    }

    @ParameterizedTest
    @EnumSource(Piece.class)
    void everyMaxedPieceCosts39InAnyOrder(Piece piece) {
        for (Ench protection : List.of(PROTECTION, FIRE_PROTECTION, BLAST_PROTECTION, PROJECTILE_PROTECTION)) {
            Map<Ench, Integer> book = maxed(piece, protection);
            assertEquals(39, total(piece, List.of(book), DEFAULT));
            List<Map<Ench, Integer>> single = new ArrayList<>();
            book.forEach((ench, level) -> single.add(Map.of(ench, level)));
            for (List<Map<Ench, Integer>> order : permutations(single)) assertEquals(39, total(piece, order, DEFAULT));
        }
    }

    @Test
    void theCostTable() {
        assertEquals(12, EnchantRules.cost(HEAD, PROTECTION, 4, DEFAULT));
        assertEquals(15, EnchantRules.cost(HEAD, THORNS, 3, DEFAULT));
        assertEquals(12, EnchantRules.cost(HEAD, RESPIRATION, 3, DEFAULT));
        assertEquals(12, EnchantRules.cost(TAIL, DEPTH_STRIDER, 3, DEFAULT));
        assertEquals(20, EnchantRules.cost(BODY, PROTECTION, 4, DEFAULT));
        assertEquals(7, EnchantRules.cost(NECK, THORNS, 1, DEFAULT));
        assertEquals(19, EnchantRules.cost(NECK, THORNS, 3, DEFAULT));
        assertEquals(0, EnchantRules.cost(NECK, THORNS, 0, DEFAULT));
    }

    @Test
    void upgradesPayTheDifference() {
        assertEquals(12, EnchantRules.infuse(NECK, Map.of(THORNS, 1), Map.of(THORNS, 3), DEFAULT).cost());
        for (Piece piece : Piece.values())
            for (Ench ench : Ench.values()) {
                if (!ench.fits(piece)) continue;
                for (double scale : new double[] {1.0, 0.75, 1.3}) {
                    Settings settings = new Settings(EnumSet.allOf(Ench.class), false, scale, 0);
                    int whole = total(piece, List.of(Map.of(ench, ench.maxLevel)), settings);
                    for (int step = 1; step < ench.maxLevel; step++)
                        assertEquals(whole, total(piece, List.of(Map.of(ench, step), Map.of(ench, ench.maxLevel)), settings));
                }
            }
    }

    @Test
    void booksThatDoNothingAreRejected() {
        assertNull(EnchantRules.infuse(HEAD, Map.of(), Map.of(), DEFAULT));
        assertNull(EnchantRules.infuse(BODY, Map.of(), Map.of(RESPIRATION, 3, DEPTH_STRIDER, 3), DEFAULT));
        assertNull(EnchantRules.infuse(HEAD, Map.of(), Map.of(DEPTH_STRIDER, 3), DEFAULT));
        assertNull(EnchantRules.infuse(TAIL, Map.of(), Map.of(RESPIRATION, 3), DEFAULT));
        assertNull(EnchantRules.infuse(NECK, Map.of(THORNS, 3), Map.of(THORNS, 3), DEFAULT));
        assertNull(EnchantRules.infuse(NECK, Map.of(THORNS, 3), Map.of(THORNS, 1), DEFAULT));
    }

    @Test
    void protectionsExcludeEachOther() {
        assertNull(EnchantRules.infuse(BODY, Map.of(PROTECTION, 1), Map.of(FIRE_PROTECTION, 4), DEFAULT));
        // The clash is skipped, not charged, and the rest of the book still goes on.
        Infusion mixed = EnchantRules.infuse(BODY, Map.of(PROTECTION, 1), Map.of(FIRE_PROTECTION, 4, THORNS, 3), DEFAULT);
        assertEquals(new Infusion(Map.of(THORNS, 3), 19), mixed);
        assertEquals(Map.of(PROTECTION, 2),
                EnchantRules.infuse(BODY, Map.of(), Map.of(BLAST_PROTECTION, 4, PROTECTION, 2), DEFAULT).changes());
    }

    @Test
    void levelsAreCapped() {
        assertEquals(new Infusion(Map.of(PROTECTION, 4), 20),
                EnchantRules.infuse(BODY, Map.of(), Map.of(PROTECTION, 10), DEFAULT));
    }

    @Test
    void settings() {
        Settings discounted = new Settings(EnumSet.allOf(Ench.class), false, 0.75, 0);
        for (Piece piece : Piece.values()) assertEquals(29, total(piece, List.of(maxed(piece, PROTECTION)), discounted));

        Settings special = new Settings(EnumSet.allOf(Ench.class), false, 1.0, 1);
        assertEquals(20, EnchantRules.cost(BODY, PROTECTION, 4, special));
        assertEquals(16, EnchantRules.cost(BODY, FIRE_PROTECTION, 4, special));
        assertEquals(4, EnchantRules.cost(HEAD, FIRE_PROTECTION, 4, new Settings(EnumSet.allOf(Ench.class), false, 1.0, 4)));

        Settings bodyAndNeck = new Settings(EnumSet.allOf(Ench.class), true, 1.0, 0);
        assertNull(EnchantRules.infuse(HEAD, Map.of(), Map.of(THORNS, 3), bodyAndNeck));
        assertNull(EnchantRules.infuse(TAIL, Map.of(), Map.of(THORNS, 3), bodyAndNeck));
        assertNotNull(EnchantRules.infuse(NECK, Map.of(), Map.of(THORNS, 3), bodyAndNeck));
        assertNotNull(EnchantRules.infuse(BODY, Map.of(), Map.of(THORNS, 3), bodyAndNeck));

        Settings noThorns = new Settings(EnumSet.complementOf(EnumSet.of(THORNS)), false, 1.0, 0);
        assertNull(EnchantRules.infuse(BODY, Map.of(), Map.of(THORNS, 3), noThorns));

        // Free would mean an anvil that won't hand the armor over.
        Settings free = new Settings(EnumSet.allOf(Ench.class), false, 0, 0);
        assertEquals(1, EnchantRules.infuse(BODY, Map.of(), Map.of(THORNS, 3), free).cost());
    }
}
