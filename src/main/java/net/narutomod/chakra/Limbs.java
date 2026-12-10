package net.narutomod.chakra;

/** Общие для клиента и сервера числа чакры в конечностях и контроля. */
public final class Limbs {
    /** Сколько чакры помещается в ноги / руки. */
    public static final float CAP = 40f;
    /** Ходьба по воде: встать можно, если в ногах от MIN до MAX; держаться — пока не меньше MIN. */
    public static final float WATER_MIN = 10f, WATER_MAX = 30f;
    /** Ходьба по стене: столько чакры в ногах нужно, чтобы держаться. */
    public static final float WALL_MIN = 12f;
    /** Меньше этого в ногах — усиленного прыжка/рывка не будет. */
    public static final float BOOST_MIN = 4f;
    /** Сколько чакры максимум уходит на один прыжок/рывок. */
    public static final float BOOST_USE = 15f;
    /** Ниже этого контроля ходьба по воде и стенам требует печати концентрации. */
    public static final float LOW_CONTROL = 0.25f;
    /** Печать экономной концентрации повышает контроль на столько. */
    public static final float CONCENTRATION_BONUS = 0.25f;

    public static float effectiveControl(float control, boolean concentration) {
        return Math.min(1f, control + (concentration ? CONCENTRATION_BONUS : 0f));
    }

    public static boolean canWalkOnSurfaces(float control, boolean concentration) {
        return control >= LOW_CONTROL || concentration;
    }

    private Limbs() {}
}
