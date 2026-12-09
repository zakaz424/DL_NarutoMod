package net.narutomod.chakra;

import net.narutomod.jutsu.Jutsu;

/** Временное (не сохраняемое) состояние каста: сложенная техника и влитая чакра. */
public class CastState {
    public Jutsu prepared;
    public long preparedAt;
    public boolean infusing;
    public float infused;

    public void reset() {
        prepared = null;
        infusing = false;
        infused = 0f;
    }
}
