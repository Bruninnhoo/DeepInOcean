package dev.brunodev.ships;

/** Every entity, through a mixin: whatever is in the water goes up and down with the waves. */
public interface Floater {
    /** Once per tick: finds the wave here and, when in the water, moves along with it. */
    void ships$ride();

    /** How far the water here is above where its blocks are. */
    double ships$rise();
}
