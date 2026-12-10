package net.narutomod.chakra;

import java.util.List;

import net.narutomod.jutsu.HandSeal;
import net.narutomod.jutsu.Jutsu;

/** Временное (не сохраняемое) состояние каста: сложенная техника, влитая чакра, что уже отослано клиенту. */
public class CastState {
    public Jutsu prepared;
    /** Какими именно печатями сложена техника (для опыта печатей). */
    public List<HandSeal> preparedSeals = List.of();
    public long preparedAt;
    public boolean infusing;
    public float infused;

    // Для медитации: положение в прошлом тике.
    public double lastX = Double.NaN, lastZ = Double.NaN;
    public int stillTicks;

    // Последнее отправленное клиенту состояние (NaN — ещё не отправляли).
    public float sentSpirit = Float.NaN, sentSpiritMax, sentBody, sentBodyMax;
    public int sentPrepared = -2;
    public boolean sentInfusing;
    public boolean skillDirty = true;

    public void reset() {
        prepared = null;
        preparedSeals = List.of();
        infusing = false;
        infused = 0f;
    }
}
