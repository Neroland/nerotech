package za.co.neroland.nerotech.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A lent boost lapses by itself, never adds up and never helps a machine to cheaper work. */
class FieldBoostTest {

    private final FieldBoost boost = new FieldBoost();

    @Test
    void aMachineWithoutABoostIsOrdinary() {
        assertFalse(this.boost.active(0));
        assertEquals(1.0D, this.boost.speedFactor(0));
        assertEquals(1.0D, this.boost.energyFactor(0));
    }

    @Test
    void aBoostLapsesByItself() {
        assertTrue(this.boost.lend(100, 140, 2000, 4000));
        assertEquals(2.0D, this.boost.speedFactor(139));
        assertEquals(4.0D, this.boost.energyFactor(139));
        assertEquals(1.0D, this.boost.speedFactor(140));
        assertEquals(1.0D, this.boost.energyFactor(140));
    }

    @Test
    void twoBoostersNeverAddUp() {
        assertTrue(this.boost.lend(0, 40, 2000, 4000));
        assertFalse(this.boost.lend(1, 80, 1500, 2000));
        assertEquals(2.0D, this.boost.speedFactor(10));
        assertTrue(this.boost.lend(2, 60, 2000, 4000));
        assertEquals(2.0D, this.boost.speedFactor(50));
        assertTrue(this.boost.lend(60, 80, 1500, 2000));
        assertEquals(1.5D, this.boost.speedFactor(70));
    }

    @Test
    void aBoostNeverMakesWorkCheaperOrEndless() {
        assertFalse(this.boost.lend(0, 40, 500, 500));
        assertFalse(this.boost.lend(50, 40, 2000, 4000));
        assertTrue(this.boost.lend(0, 40, 1_000_000, 0));
        assertEquals(4.0D, this.boost.speedFactor(1));
        assertEquals(1.0D, this.boost.energyFactor(1));
    }
}
