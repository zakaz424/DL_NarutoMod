package net.chakrajutsu.client;

import net.chakrajutsu.jutsu.HandSeal;

/**
 * Что из движения даёт стойка (хозяин, 22.12):
 * <ul>
 *   <li>Тигр — прыжки на чакре сразу на наибольшей скорости (дороже, StanceEffects.TIGER_COST), рывки к врагу, за спину, на блок и к кунаю,
 *       рывки R в воздухе; темпа нет;</li>
 *   <li>Лошадь — прыжки на чакре с разгоном, как задуман темп, до скорости темпа, дальше на темпе (окна отскока, инерция); тех рывков нет;</li>
 *   <li>обе — всё; ни одной — ванильное движение (ногам чакру дают только Тигр и Лошадь);</li>
 *   <li>Обезьяна с зарядом — висишь на Shift, пока в ней есть чакра; без неё соскальзываешь (ClientMovement, GRAB_SLIP);</li>
 *   <li>Птица с зарядом — призрачный прицел прыжка (JumpGhost).</li>
 * </ul>
 */
public final class StanceMove {
    /** Ниже этой доли заряда точка считается пустой. */
    private static final float CHARGED = 0.02f;

    /** То же для общих классов (jutsu.EarthHands). */
    public static boolean hasSeal(HandSeal s) {
        return has(s);
    }

    static boolean has(HandSeal s) {
        for (int id : ClientState.stance) if (id == s.ordinal()) return true;
        return false;
    }

    static boolean charged(HandSeal s) {
        return has(s) && ClientState.pointFill[s.ordinal()] > CHARGED;
    }

    static boolean tiger() {
        return net.chakrajutsu.chakra.Stance.dashes(net.chakrajutsu.chakra.Stance.seals(ClientState.stance));
    }

    static boolean horse() {
        return net.chakrajutsu.chakra.Stance.tempo(net.chakrajutsu.chakra.Stance.seals(ClientState.stance));
    }

    /** Лошадь без Тигра (новые клавиши): прыжки с разгоном на её чакре, без рывков. */
    static boolean horseOnly() {
        return !ClientState.legacyKeys && horse() && !tiger();
    }

    static boolean monkey() {
        return charged(HandSeal.MONKEY);
    }

    static boolean bird() {
        return charged(HandSeal.BIRD);
    }

    private StanceMove() {}
}
