package net.chakrajutsu.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Прыжок на чакре, приземление пружиной, перекат и рывки: с земли и пять подряд в воздухе, каждый со своей фигурой,
 * отскоки, сальто назад, рывок вниз и толчок от стены. Чистая математика без игры, счёт как в BijuGait: x влево, y вверх от земли,
 * z вперёд, пиксели; наружу отдаются готовые части модели. Таз ведёт, корпус и руки догоняют его на пружинах. В сальто и перекате тело крутится вокруг своего центра,
 * а центр летит ровно.
 */
class NinjaLeap {
    static final int AIR = 1, LAND = 2, ROLL = 3, DASH = 4, PUSH = 5;
    /** Рывки в воздухе: PUSH — первый, дальше по счёту до пятого. */
    static final int PUSH_LAST = PUSH + 4;
    /** Отскок в ритме (вперёд или вбок), сальто назад, рывок вниз. */
    static final int HOP = 10, FLIP = 11, DIVE = 12;
    /** Толчок ногами от стены. */
    static final int KICK = 13;
    /** Подкат: лёг на бедро, одна нога вытянута вперёд, рука скользит по земле позади. */
    static final int SLIDE = 14;

    final BijuGait.Part body = new BijuGait.Part(), head = new BijuGait.Part();
    final BijuGait.Part[] arms = {new BijuGait.Part(), new BijuGait.Part()}, legs = {new BijuGait.Part(), new BijuGait.Part()};
    /** Насколько голова кувыркается вместе с телом (0…1); иначе она смотрит, куда смотрит игрок. */
    float tuck;

    /** Каналы позы: таз, наклоны таза и корпуса, левая и правая рука, левая и правая ступня, кисти, голова (в перекате), наклон всего тела по ходу полёта, куда смотрят локти. */
    static final int HIP = 0, PEL = 3, TORSO = 6, HL = 9, HR = 12, FL = 15, FR = 18, WL = 21, WR = 22, HEAD = 23, TIP = 24, ELBOW = 25, SIZE = 28;
    /** Пружина: частота, затухание, отклик — для таза, его наклона, корпуса, рук. Ступни без пружин. */
    private static final float[][] SPRING = {{7f, .7f, 1f}, {6.5f, .7f, 1f}, {5f, .55f, .8f}, {6f, .55f, .9f}, {6f, .55f, .9f}};
    private static final float[] SPRING_WRIST = {4.5f, .42f, 0f}, SPRING_HEAD = {4f, .48f, .3f};
    /** Подкат: сел на согнутую ногу, лёг на бедро, качнулся вперёд и встал. */
    private static final float[] SIT = {-.5f, 6.4f, -2.5f, -.15f, .2f, .05f, .05f, .2f, .04f, 8.5f, 13, 4, -9.1f, 7.4f, -7.2f, 2.6f, 1.2f, 7, -3, 0, 0, 0, 0, .22f, 0, .8f, .2f, -.6f};
    private static final float[] GROUND = {-.6f, 2.5f, -3, -1.34f, .28f, .05f, -1.36f, .34f, .04f, 7.5f, 5.5f, -3.5f, -11.3f, .9f, -19.7f, 2.6f, .5f, 8.6f, -3.6f, .2f, 2.2f, 0, 0, -.42f, 0, .8f, .3f, -.3f};
    private static final float[] RISING = {-.3f, 6.8f, -2.5f, .35f, .1f, 0, .6f, .1f, 0, 8, 8, 1, -8, 8, -6, 2.4f, 3.5f, 4.5f, -2.3f, 0, -1.5f, 0, 0, -.1f, 0, .6f, .5f, -.3f};
    /** Прыжок из подката: собрался, вытолкнулся со взмахом руки, летит широко, тянется к земле. */
    private static final float[] CROUCH = {-.3f, 5.4f, -2.2f, .75f, .1f, 0, 1.05f, .08f, 0, 8, 8, -9, -8.5f, 8, -9, 3, .4f, 3, -2.8f, 0, -1, 0, 0, -.4f, 0, .6f, .5f, -.3f};
    private static final float[] BURST = {0, 12.8f, 1, .2f, 0, 0, .12f, 0, 0, 8, 29, 6, -8.5f, 14, -6, 2.2f, 8.6f, 5.5f, -2, -.5f, -5.5f, 0, 0, -.35f, 0, .7f, .1f, -.5f};
    private static final float[] VAULT = {0, 12, 0, .5f, 0, -.02f, .56f, 0, -.02f, 12.5f, 18.5f, -4, -12.5f, 17.5f, -5, 2.3f, 6.5f, 5, -2.2f, 4.5f, -9.5f, 0, 0, 0, 0, .3f, -.6f, -.6f};
    private static final float[] DROP = {0, 12, 0, .3f, .05f, 0, .4f, -.05f, 0, 12, 23.5f, -2.5f, -11.5f, 23, -3.5f, 2.4f, .8f, 6, -2.4f, 5, -6, 0, 0, .28f, 0, .6f, -.7f, -.2f};
    /** Куда смотрит голова в подкате: вбок и чуть набок (радианы). */
    private static final float ASLANT = -.62f, COCKED = .12f;
    static final float STEP = 1f / 120f, PI2 = (float) (Math.PI * 2);

    /** Толчок одной ногой, колено вверх. */
    private static final float[] UP = {0, 12.3f, .5f, .36f, -.05f, 0, .4f, .04f, 0, 8, 13.5f, -4.5f, -8, 13.5f, -4.5f, 2, .6f, -5.5f, -2.2f, 8.5f, 6, 0, 0, 0, -.1f, .6f, .2f, -.7f};
    /** Верхняя точка: летит на прямой спине, ноги подобраны. */
    private static final float[] TOP = {0, 12, 0, .46f, .03f, .02f, .52f, -.03f, .02f, 12.5f, 19.5f, -3.5f, -12.5f, 18.5f, -4, 2.6f, 5.5f, -6, -2.6f, 7.2f, 3, 0, 0, 0, 0, .4f, .9f, -.4f};
    /** Падает: руки разошлись, ступни ищут землю. */
    private static final float[] DOWN = {0, 12, 0, .22f, .05f, 0, .3f, -.05f, 0, 14.8f, 25.4f, -.4f, -14.6f, 25, -1, 3, 2.5f, -4.5f, -2.8f, .6f, 4.5f, 0, 0, 0, .05f, .4f, .7f, -.5f};
    /** Приземлился: глубокий присед, рука на земле; потом чуть приподнялся и ждёт. */
    private static final float[] HIT = {0, 5.4f, -2, .85f, -.25f, -.05f, 1.25f, .12f, -.08f, 10, 15, -3.5f, -5.5f, .4f, 8.5f, 4.4f, 0, -6.5f, -3.8f, 0, 4, 0, -1.2f, 0, 0, .8f, .4f, -.3f};
    private static final float[] WAIT = {0, 6.3f, -1.8f, .85f, -.25f, -.05f, 1.12f, .12f, -.06f, 10, 14, -3, -5.5f, .4f, 8.5f, 4.4f, 0, -6.5f, -3.8f, 0, 4, 0, -1.2f, 0, 0, .8f, .4f, -.3f};
    /** Перекат: нырнул на руки, свернулся, выходит на одно колено. Наклон всего тела считается отдельно. */
    private static final float[] TUCK = {0, 8, -1.5f, 1.35f, 0, .1f, 2.1f, .1f, .12f, 4, 1, 11, -5, 2, 9, 3, 1.5f, -2.5f, -3, 1, -5, -.8f, -.8f, 2.9f, 0, .7f, -.2f, -.5f};
    private static final float[] BALL = {0, 7, -4.5f, 1.75f, 0, .1f, 2.35f, .1f, .1f, 5.4f, 4.4f, 4.5f, -5.4f, 4.4f, 4.5f, 2.6f, 2.2f, -1.5f, -2.6f, 2.2f, -2.5f, 0, 0, 2.75f, 0, 1, .2f, 0};
    private static final float[] OUT = {0, 6.6f, -3, .95f, -.1f, 0, 1.3f, .05f, 0, 8, 10, -6, -8, 10, -6, 2.4f, 0, 3.5f, -2.4f, 1.5f, -6.5f, 0, 0, .1f, 0, .5f, -.5f, -.7f};
    /** Рывок с земли: сжался, потом стелется почти лёжа, толчковая нога вытянута назад. */
    private static final float[] PRESS = {0, 7.8f, -3, .6f, 0, 0, .62f, 0, 0, 7.2f, 14.5f, -7.5f, -7.2f, 14.5f, -7.5f, 2.2f, 1.5f, -9, -2.2f, 0, 2, 0, 0, 0, 0, .6f, .5f, -.3f};
    private static final float[] GLIDE = {0, 8.9f, -2, .7f, 0, 0, .7f, 0, 0, 7, 17, -5.4f, -7, 17, -5.4f, 1.9f, 3.6f, -13, -1.9f, 3.5f, 3.5f, 0, 0, .05f, 0, .6f, .5f, -.3f};
    /** Рывок спиной вперёд: лицом к противнику, таз уходит назад, руки и ноги запаздывают. */
    private static final float[] RETREAT = {0, 8.6f, -1.5f, .5f, 0, 0, .72f, 0, 0, 7.5f, 13, 6, -7, 11, 7.5f, 2.6f, .4f, 7.5f, -2.4f, 2.4f, 1.5f, 0, 0, 0, 0, .7f, .3f, -.5f};
    private static final float[] RETREAT_AIR = {0, 12, -1, .3f, 0, 0, .5f, 0, 0, 8.5f, 16.5f, 6, -8, 14.5f, 7, 2.6f, 2.2f, 6.5f, -2.4f, 5.5f, 4, 0, 0, 0, 0, .7f, .3f, -.5f};
    /** Рывок в воздухе: поджался, вытолкнулся от облачка струной. Дальше фигура: летит стрелой, колено поджато; винт, сальто с выносом ноги, крылья, сверло. */
    private static final float[] GATHER = {0, 12, -1, .5f, 0, 0, .7f, 0, 0, 6.5f, 12, 9, -6.5f, 12, 9, 2.4f, 6.2f, 2.5f, -2.4f, 5.4f, .5f, 0, 0, .15f, 0, .5f, -.5f, -.7f};
    private static final float[] SHOT = {0, 12.4f, 0, .1f, 0, 0, .12f, 0, 0, 7.2f, 13.4f, -5, -7.2f, 13.4f, -5, 1.9f, -.3f, -.8f, -1.9f, -.1f, -1.6f, 0, 0, -.3f, .55f, .6f, .5f, -.3f};
    private static final float[] SOAR = {0, 12, 0, .12f, 0, 0, .12f, 0, 0, 7.2f, 14.2f, -6, -7.2f, 14.2f, -6, 1.9f, 7.4f, 5.6f, -1.9f, -.1f, -2.4f, 0, 0, -.3f, .58f, .6f, .5f, -.3f};
    private static final float[] SCREW = {0, 12, 0, 0, 0, 0, 0, 0, 0, -2.6f, 18.5f, 4.6f, 2.6f, 17, 4.8f, 1.5f, -.2f, -.3f, -1.5f, -.2f, .3f, 0, 0, -.15f, 1.1f, 1, -.4f, .1f};
    private static final float[] ARROW = {0, 12, 0, 0, 0, 0, 0, 0, 0, 9, 13.5f, -3, -9, 13.5f, -3, 2.8f, .2f, -1.5f, -2.8f, .6f, 1, 0, 0, -.35f, .62f, .6f, .5f, -.3f};
    private static final float[] CURL = {0, 9, -3, 1, 0, 0, 1.65f, 0, 0, 4.8f, 6, 5.5f, -4.8f, 6, 5.5f, 2.3f, 3.8f, 0, -2.3f, 3.8f, -.8f, 0, 0, 1.9f, .75f, 1, .2f, 0};
    private static final float[] HURDLE = {0, 12, 0, .3f, .1f, 0, .4f, .15f, 0, 11.5f, 16.5f, 4, -10.5f, 15.5f, -5.5f, 2.2f, 4.5f, -9, -2.2f, 8.2f, 9.5f, 0, 0, -.2f, .25f, .5f, .5f, -.5f};
    private static final float[] WINGS = {0, 12, 0, -.12f, 0, 0, -.2f, 0, 0, 15.2f, 22.6f, -1.8f, -15.2f, 22.6f, -1.8f, 2.2f, .6f, -3, -2.2f, 1.6f, -3.8f, 0, 0, -.5f, .85f, .1f, -.6f, -.6f};
    private static final float[] COCK = {0, 12, 0, 0, -.25f, 0, .05f, -.6f, 0, 6.5f, 16, 4, -7.5f, 17, -7, 2.2f, 3, -1.5f, -2.2f, 1.5f, 1, 0, 0, -.3f, 0, .8f, -.3f, -.5f};
    private static final float[] DRILL = {0, 12.2f, 0, 0, .12f, -.14f, 0, .28f, -.4f, 8.2f, 10.6f, -1.6f, -4.4f, 36, 1.2f, 1.6f, -.3f, -.4f, -1.6f, -.1f, .4f, 0, 0, -.2f, 1.15f, .8f, .05f, -.45f};
    /** Докрутил: раскинул руки и ноги, вращение погасло; дальше падает, как из прыжка. */
    private static final float[] SPREAD = {0, 12, 0, .15f, 0, 0, .12f, 0, 0, 14.5f, 20.5f, 1, -14.5f, 20.5f, 1, 4.6f, 2.4f, 1.5f, -4.6f, 3.4f, -2.5f, 0, 0, .1f, .5f, .4f, .8f, -.4f};
    /** Сколько секунд поджат перед толчком. Обороты винта, сальто и сверла: с какой секунды после толчка и сколько длятся. */
    private static final float TUCKED = .1f, SCREW_AT = .07f, SCREW_TIME = .4f, FLIP_AT = .03f, FLIP_TIME = .47f, DRILL_AT = .05f, DRILL_TIME = .56f;
    /** Отскок: толкнулся левой, летит в широком шаге, встаёт на правую. */
    private static final float[] BOUND = {0, 11.8f, .5f, .62f, -.06f, 0, .66f, .05f, 0, 7, 13, -7.5f, -7, 13, -7.5f, 1.9f, .6f, -9, -2, 8.6f, 7, 0, 0, 0, 0, .6f, .5f, -.3f};
    private static final float[] STRIDE = {0, 12, 0, .7f, -.05f, 0, .76f, .04f, 0, 7.4f, 14.5f, -8, -7.4f, 14.5f, -8, 1.9f, 6, -12.5f, -2, 7, 10.5f, 0, 0, 0, 0, .6f, .5f, -.3f};
    private static final float[] REACH = {0, 11.6f, -1, .55f, 0, 0, .62f, 0, 0, 7.6f, 15, -7.5f, -7.6f, 15, -7.5f, 1.9f, 7, -8, -2, .8f, 9.5f, 0, 0, 0, 0, .6f, .5f, -.3f};
    /** Наклон в отскоке (радианы) — от скорости: лёгкий на SLOW пикселях в секунду, самый низкий только на пределе полёта, 2,2 блока за тик (Бог шиноби). */
    private static final float SLOW = 70f, FASTEST = 704f, LEAN = .28f, LEAN_MAX = .68f;
    /** Отскок влево: клонится туда, куда летит, толчковая нога тянется следом. */
    private static final float[] ASIDE = {.5f, 11.6f, 0, .25f, 0, -.42f, .35f, .05f, -.6f, 11, 12.5f, -4.5f, -6, 20, -5.5f, 8, 6.5f, 1.5f, -9.5f, .8f, -1, 0, 0, 0, 0, .6f, .3f, -.6f};
    private static final float[] ASIDE_FAR = {0, 12, 0, .3f, 0, -.38f, .4f, .05f, -.5f, 12.5f, 14.5f, -4.5f, -9, 20.5f, -5, 8.5f, 5.5f, 1.5f, -9.5f, 4, -3.5f, 0, 0, 0, 0, .6f, .3f, -.6f};
    private static final float[] ASIDE_DOWN = {0, 11.6f, 0, .2f, 0, -.05f, .3f, 0, -.1f, 12.5f, 18, -3, -12, 19, -3, 7.5f, .6f, 1.5f, -4.5f, 3, -2, 0, 0, 0, 0, .5f, -.5f, -.7f};
    /** Сальто назад: взмахнул руками, сжался, раскрылся. */
    private static final float[] SWING = {0, 12.8f, 0, -.1f, 0, 0, -.28f, 0, 0, 6.5f, 33, 3, -6.5f, 33, 3, 2.2f, -.4f, 3.5f, -2.2f, -.4f, 2.5f, 0, 0, -.25f, 0, .9f, -.1f, .4f};
    private static final float[] BACK = {0, 9.5f, -3, .8f, 0, 0, 1.4f, 0, 0, 5, 7, 6, -5, 7, 6, 2.4f, 4.4f, 1, -2.4f, 4.4f, .2f, 0, 0, 1.1f, 0, 1, .2f, 0};
    private static final float[] UNFOLD = {0, 12, 0, .1f, 0, 0, .22f, 0, 0, 14, 20, 1.5f, -14, 20, 1.5f, 3.4f, 1.2f, 3.5f, -3.2f, 2, -1.5f, 0, 0, .35f, 0, .4f, .8f, -.4f};
    /** Рывок вниз: сложился, летит головой вниз стрелой, у самой земли сжимается и переворачивается на ноги. */
    private static final float[] BOW = {0, 11, -1, .7f, 0, 0, 1.1f, 0, 0, 9, 14, -6, -9, 14, -6, 2.3f, 4.5f, -3, -2.3f, 5.5f, -1.5f, 0, 0, .5f, 0, .6f, .5f, -.3f};
    private static final float[] PLUNGE = {0, 12, 0, .04f, 0, 0, 0, 0, 0, 7.6f, 12.5f, -3, -7.6f, 12.5f, -3, 2, -.2f, -1.8f, -2, 1.4f, -.2f, 0, 0, -.55f, 0, .6f, .5f, -.3f};
    private static final float[] OVER = {0, 9.5f, -3, .95f, 0, 0, 1.55f, 0, 0, 5, 7, 5.5f, -5, 7, 5.5f, 2.4f, 4, 0, -2.4f, 4, -.8f, 0, 0, 1.6f, 0, 1, .2f, 0};
    /** Толчок от стены: сжался, упёршись ногами, и вылетел струной, рука впереди. */
    private static final float[] COIL = {0, 6.4f, 1, .75f, 0, 0, 1, 0, 0, 7.5f, 8, -3, -7.5f, 8, -3, 2.4f, 0, 2.5f, -2.4f, 0, -1.5f, 0, 0, 0, 0, .6f, .5f, -.3f};
    private static final float[] LAUNCH = {0, 12.6f, 0, -.05f, 0, 0, -.08f, 0, 0, 6.5f, 33, 2, -7, 14, -2.5f, 2, -.6f, .2f, -2, .6f, -1, 0, 0, -.3f, 1, .8f, 0, -.4f};
    /** Сальто назад: когда начинается и сколько длится. Переворот у земли: сколько длится; на сколько раньше земли заканчивается (падение ускоряется); если до земли меньше LOW секунд, вниз головой не летит. */
    private static final float BACK_AT = .07f, BACK_TIME = .47f, UPRIGHT = .2f, AHEAD = .04f, LOW = .36f;
    /** Летит под таким углом к взгляду (радианы) или больше — летит спиной вперёд. Насколько голова может отвернуться от груди. */
    private static final float BACKWARD = 2f, NECK = 1.15f;
    /** Перекат по секундам: свернулся, начал раскрываться, раскрылся, встал. */
    private static final float ROUND = .1f, OPEN = .22f, RISE = .37f, STAND = .49f, DONE = .57f;
    /** Тело ещё не докрутило столько (радианы), когда начинает раскрываться. */
    private static final float LEFT_OVER = 1.15f;

    final float[] x = new float[SIZE], y = new float[SIZE], v = new float[SIZE], goal = new float[SIZE];
    /** Насколько ладони прибиты к точке, куда тянутся: правая, левая (0…1). */
    final float[] pin = new float[2];
    /** На сколько довернуть голову (радианы, влево), чтобы шея не скрутилась, когда тело летит вбок. */
    float neck;
    float tilt = 1f, over;
    /** Насколько лежит в подкате (0…1), сколько секунд встаёт после него. */
    private float lying, rising;
    private float twist, face, tumble, spin, ground, lift, held, plant, last, falls, near, turning;
    private final Vector3f center = new Vector3f(), leaving = new Vector3f();
    private int kind;
    boolean fresh = true;
    private boolean sprung, leftLeads, aside, feetFirst, backward;

    void reset() {
        fresh = true;
    }

    /** Тело игрока повернулось (радианы, вправо): поза в мире остаётся на месте, пока сама не довернётся. */
    void follow(float turn) {
        if (this.kind == ROLL || this.kind == SLIDE || flies()) twist += turn;
    }

    private boolean flies() {
        return kind >= DASH && kind != HOP && kind != FLIP && kind != SLIDE;
    }

    /** Рывок и толчок: тело поворачивается туда, куда летит, и летит грудью вперёд, а не заваливается набок. */
    private boolean faces() {
        return flies() && !(kind == DIVE && backward) && !lies();
    }

    /** Четвёртый рывок в воздухе спиной вперёд: ложится на спину и раскидывает руки, лицом к тому, от кого улетает. */
    private boolean lies() {
        return kind == PUSH + 3 && backward;
    }

    /**
     * kind — что за движение (0 — закончилось, поза держится, пока её сменяет другая), t — секунды с его начала, rise и fast — скорость вверх и
     * по горизонтали (пиксели в секунду), steep — куда летит (0 — вверх, 1 — ровно, 2 — вниз), ahead — насколько летит лицом вперёд (0…1:
     * прыжок на месте или спиной — тело прямее), side — куда летит относительно взгляда тела (радианы, влево), near — через сколько секунд земля,
     * other — ведёт другая нога.
     */
    void step(float dt, int kind, float t, float rise, float fast, float steep, float ahead, float side, float near, boolean other) {
        this.near = near;
        if (kind != 0 && (kind != this.kind || t < last)) {
            sprung = kind == AIR && !fresh && this.kind == SLIDE;
            this.kind = kind;
            tumble = wrap(tumble);
            spin = wrap(spin);
            leaving.set(center);
            aside = kind == HOP && ahead < .5f;
            feetFirst = near < LOW;
            turning = 0f;
        }
        // Первые мгновения скорость ещё прежняя, поэтому куда летит, решается не сразу.
        if (kind != 0 && t < TUCKED + .08f) backward = Math.abs(side) > BACKWARD;
        if (kind != 0) last = t;
        dt = Math.min(dt, .1f);
        boolean faces = faces();
        float turned = this.kind == ROLL || this.kind == SLIDE || this.kind == DIVE && backward || lies() ? side : !faces ? 0f : backward ? wrap(side - PI2 / 2f) : side, straight = this.kind == AIR || this.kind == HOP && !aside ? ahead : 1f, whole = this.kind == ROLL || this.kind == SLIDE || faces ? 1f : 0f;
        // Закончилось движение — поза замирает, только начатый оборот докручивается.
        rising = kind == 0 && this.kind == SLIDE ? rising + dt : 0f;
        if (kind != 0 || this.kind == ROLL || this.kind == SLIDE) aim(t, rise, fast, steep, ahead, side, other);
        if (fresh) {
            System.arraycopy(goal, 0, x, 0, SIZE);
            System.arraycopy(goal, 0, y, 0, SIZE);
            java.util.Arrays.fill(v, 0f);
            tilt = straight;
            twist = turned;
            face = whole;
            tumble = spin = ground = held = lift = lying = 0f;
            if (this.kind == ROLL) y[TIP] = .3f;
        }
        int n = Math.max(1, (int) Math.ceil(dt / STEP));
        float h = dt / n;
        for (int i = 0; i < n && h > 0f; i++) spring(h);
        lying = clamp(lying + (this.kind == SLIDE && rising <= 0f ? dt / .12f : -dt / .1f), 0f, 1f);
        tilt += (straight - tilt) * (1f - (float) Math.exp(-dt * 10f));
        // С бока на бок разворачивается через грудь, а не через спину.
        float left = faces ? turned - wrap(twist) : wrap(turned - twist);
        twist = wrap(twist + left * (1f - (float) Math.exp(-dt * 16f)));
        face += (whole - face) * (1f - (float) Math.exp(-dt * 16f));
        neck = face * (twist - clamp(twist, -NECK, NECK));
        ground = clamp(ground + (this.kind == ROLL && t < DONE ? dt : -dt) / .07f, 0f, 1f);
        turn(dt, t - TUCKED, t, other ? -1f : 1f);
        over = y[TIP] + tumble;
        boolean flips = this.kind == FLIP && t < BACK_AT + BACK_TIME || tumbles() || this.kind == DIVE && !feetFirst && turning < UPRIGHT;
        if (flips) {
            // Где был бы центр тела без оборота: там он и остаётся.
            float all = over;
            over = 0f;
            solve();
            center.set(middle());
            over = all;
        }
        solve();
        if (fresh) leaving.set(middle());
        fresh = false;
        settle(dt, t, flips);
    }

    /** Рывок в воздухе спиной вперёд вместо винта, сальто и сверла — сальто назад. */
    private boolean tumbles() {
        return backward && (kind == PUSH + 1 || kind == PUSH + 2 || kind == PUSH_LAST);
    }

    /** Обороты тела: сальто и перекат (tumble), винт и сверло (spin); u — секунды после толчка. Прерванный оборот докручивается коротким путём. */
    private void turn(float dt, float u, float t, float way) {
        float calm = (float) Math.exp(-dt * 12f);
        tuck = 0f;
        if (kind == ROLL) {
            tumble = (PI2 - LEFT_OVER) * clamp(t / RISE, 0f, 1f) + LEFT_OVER * part(t, RISE, DONE);
            tuck = part(t, 0f, .06f) * (1f - part(t, RISE, STAND));
        } else if (tumbles()) {
            float k = clamp((u - FLIP_AT) / FLIP_TIME, 0f, 1f);
            tumble = -PI2 / .775f * (k < .2f ? k * k / .4f : k < .75f ? k - .1f : k - .1f - (k - .75f) * (k - .75f) * 2f);
            tuck = part(u, -.03f, .05f) * (1f - part(u, .4f, .52f));
        } else if (kind == PUSH + 2) {
            // Разгон, ровный ход, торможение — один непрерывный оборот.
            float k = clamp((u - FLIP_AT) / FLIP_TIME, 0f, 1f);
            tumble = PI2 / .775f * (k < .2f ? k * k / .4f : k < .75f ? k - .1f : k - .1f - (k - .75f) * (k - .75f) * 2f);
            tuck = part(u, -.03f, .05f) * (1f - part(u, .4f, .52f));
        } else if (kind == FLIP) {
            float k = clamp((t - BACK_AT) / BACK_TIME, 0f, 1f);
            tumble = -PI2 / .78125f * (k < .25f ? k * k * 2f : k < .75f ? k - .125f : k - .125f - (k - .75f) * (k - .75f) * 1.5f);
            tuck = part(t, .05f, .12f) * (1f - part(t, .44f, .6f));
        } else if (kind == DIVE) {
            if (turning > 0f || !feetFirst && near < UPRIGHT + AHEAD) turning += dt;
            tumble = PI2 * clamp(turning / UPRIGHT, 0f, 1f);
            tuck = feetFirst ? 0f : part(t, 0f, .07f) * (1f - part(turning, .1f, UPRIGHT));
        } else tumble = wrap(tumble) * calm;
        if (kind == PUSH + 1 && !backward) {
            float k = clamp((u - SCREW_AT) / SCREW_TIME, 0f, 1f);
            spin = way * PI2 * (k * .55f + .45f * part(k, 0f, 1f));
            tuck = part(u, 0f, SCREW_AT) * (1f - part(u, .47f, .6f));
        } else if (kind == PUSH_LAST && !backward) {
            // Три оборота; дальше вращение погасло, и он готовится к падению.
            float k = clamp((u - DRILL_AT) / DRILL_TIME, 0f, 1f), left = 1f - (k - .6f) / .4f;
            spin = -way * 3f * PI2 * (k < .6f ? k / .8f : 1f - .25f * left * left);
            tuck = part(u, 0f, DRILL_AT) * (1f - part(u, .61f, .72f));
        } else spin = wrap(spin) * calm;
        // Лежит в подкате: голова откинута и повёрнута вбок, а не за взглядом.
        tuck = Math.max(tuck, lying);
        // Летит лёжа: шея выгнута не до конца, голова чуть клонится вместе с телом.
        if (kind >= PUSH && kind <= PUSH_LAST && (!backward || lies())) tuck = Math.max(tuck, .5f * part(u, 0f, .06f) * (1f - falls));
    }

    /** Сдвигает готовые части: в сальто и перекате центр тела идёт ровно, в перекате тело лежит на земле нижней точкой. */
    private void settle(float dt, float t, boolean set) {
        boolean flips = set || kind == PUSH + 2 && !backward && t > TUCKED && t < TUCKED + .5f, rolls = kind == ROLL && t < DONE;
        // В подкате лежит на земле нижней точкой, а не в ней.
        if (lying > 0f) shift(new Vector3f(0f, Math.max(0f, -low()) * lying, 0f));
        Vector3f now = middle();
        if (!flips && !rolls && held <= 0f) {
            center.set(now);
            ground = lift = 0f;
            leaving.set(now);
            return;
        }
        held = clamp(held + (flips || rolls ? dt / .03f : -dt / .1f), 0f, 1f);
        float k = rolls ? part(t, 0f, DONE) : part(t, TUCKED, TUCKED + .5f);
        Vector3f to = rolls ? new Vector3f((float) Math.sin(twist), 0f, (float) Math.cos(twist)).mul(1.6f) : new Vector3f(3f * (float) Math.sin(twist), 17.5f, 3f * (float) Math.cos(twist));
        if (!set && (flips || rolls)) center.set(leaving).lerp(to, k);
        Vector3f shift = new Vector3f(center).sub(now).mul(held);
        if (ground > 0f || rolls) {
            // Опора следует за нижней точкой быстро вверх и мягко вниз: без подскоков.
            float need = -low();
            lift = ground <= dt / .07f ? need : lift + (need - lift) * (1f - (float) Math.exp(-dt * (need > lift ? 70f : 38f)));
            shift.y = lerp(shift.y * (1f - ground), lift, ground);
        }
        shift(shift);
    }

    void shift(Vector3f by) {
        move(body, by);
        move(head, by);
        for (int i = 0; i < 2; i++) {
            move(arms[i], by);
            move(legs[i], by);
        }
    }

    static void move(BijuGait.Part p, Vector3f by) {
        p.at.add(by.x, -by.y, -by.z);
    }

    /** Центр тела: середины кусков, вес — их поверхность. */
    Vector3f middle() {
        Vector3f sum = new Vector3f();
        float all = add(sum, head, 0f, -4f, 0f, 384f) + add(sum, body, 0f, 3.5f, 99f, 200f) + add(sum, body, 0f, 9.5f, BijuGait.WAIST, 152f);
        for (int i = 0; i < 2; i++) {
            float in = i == BijuGait.LEFT ? 1f : -1f;
            all += add(sum, arms[i], in, 1f, 99f, 112f) + add(sum, arms[i], in, 7f, BijuGait.ELBOW, 112f) + add(sum, legs[i], 0f, 3f, 99f, 112f) + add(sum, legs[i], 0f, 9f, BijuGait.KNEE, 112f);
        }
        return sum.div(all);
    }

    private static float add(Vector3f sum, BijuGait.Part p, float x, float y, float joint, float weight) {
        Vector3f c = new Vector3f(x, y, 0f);
        if (y > joint) c.sub(0f, joint, 0f).rotateX(p.bend).add(0f, joint, 0f);
        p.turn.transform(c).add(p.at);
        sum.add(c.x * weight, (24f - c.y) * weight, -c.z * weight);
        return weight;
    }

    /** К какой позе тянется тело. */
    private void aim(float t, float rise, float fast, float steep, float ahead, float side, boolean other) {
        plant = 0f;
        float u = t - TUCKED;
        if (backward && !lies() && kind >= PUSH && kind <= PUSH_LAST) {
            mix(GATHER, RETREAT_AIR, part(u, 0f, .07f));
            if (tumbles()) {
                then(BACK, u, .02f, .12f);
                then(UNFOLD, u, .36f, .5f);
            }
            goal[TIP] = 0f;
        } else switch (kind) {
            case SLIDE -> {
                mix(SIT, GROUND, part(t, .05f, .17f));
                then(RISING, rising, 0f, .1f);
                other = false;
            }
            case AIR -> {
                if (sprung) {
                    mix(CROUCH, BURST, part(t, 0f, .06f));
                    then(VAULT, t, .18f, .4f);
                    then(DROP, part(t, .4f, .55f) * part(-rise, 60f, 170f), 0f, 1f);
                    goal[TIP] = -.12f * part(t, 0f, .1f) * (1f - part(t, .3f, .7f));
                    other = false;
                    break;
                }
                air(rise, 1f - part(t, .12f, .3f));
                goal[HIP + 1] -= 3f * (1f - part(t, .02f, .09f)); // отталкивается с согнутой ноги
            }
            case LAND -> {
                mix(HIT, WAIT, part(t, .16f, .4f));
                float breath = part(t, .35f, .5f);
                goal[TORSO] += .03f * breath * (float) Math.sin(t * 9f);
                goal[HIP + 1] += .25f * breath * (float) Math.sin(t * 9f - .6f);
                plant = part(t, .02f, .08f);
            }
            case ROLL -> {
                mix(TUCK, BALL, part(t, .035f, ROUND));
                if (t > OPEN) goal[HEAD] = lerp(BALL[HEAD], 1.45f, part(t, OPEN, RISE));
                then(OUT, t, RISE, STAND);
            }
            case DASH -> {
                mix(PRESS, backward ? RETREAT : GLIDE, part(t, .02f, .12f));
            }
            case PUSH -> {
                shot(u);
                then(SOAR, u, .1f, .24f);
                // Летит неподвижно, только колено медленно опускается.
                float w = part(u, .25f, .8f);
                goal[FL + 1] -= 3f * w;
                goal[FL + 2] -= 2.6f * w;
            }
            case PUSH + 1 -> {
                shot(u);
                then(SCREW, u, .08f, .16f);
                then(ARROW, u, .42f, .55f);
            }
            case PUSH + 2 -> {
                shot(u);
                then(CURL, u, .06f, .13f);
                then(HURDLE, u, .36f, .5f);
            }
            case PUSH + 3 -> {
                shot(u);
                then(WINGS, u, .1f, .2f);
                if (lies()) goal[TIP] = lerp(goal[TIP], 1.32f, part(u, .1f, .2f)); // спиной вперёд лежит на спине
                float w = part(u, .15f, .3f);
                goal[PEL + 2] += .09f * w * (float) Math.sin(u * 8f);
                goal[TORSO + 2] += .12f * w * (float) Math.sin(u * 8f - .5f);
            }
            case HOP -> {
                float down = part(-rise, 50f, 130f) * part(t, .15f, .25f);
                if (aside) {
                    mix(ASIDE, ASIDE_FAR, part(t, .05f, .18f));
                    then(ASIDE_DOWN, down, 0f, 1f);
                    other = side < 0f; // поставлено влево, вправо — зеркально
                } else {
                    mix(BOUND, STRIDE, part(t, .05f, .17f));
                    then(REACH, down, 0f, 1f);
                    bow(LEAN + (LEAN_MAX - LEAN) * clamp((fast - SLOW) / (FASTEST - SLOW), 0f, 1f));
                }
            }
            case FLIP -> {
                mix(SWING, BACK, part(t, .06f, .18f));
                then(UNFOLD, t, .42f, .58f);
            }
            case DIVE -> {
                mix(BOW, PLUNGE, part(t, .02f, .08f));
                goal[TIP] = feetFirst ? .15f : Math.min(2.7f, steep * PI2 / 4f * .9f) * part(t, 0f, .08f);
                if (feetFirst) then(DOWN, t, .04f, .14f);
                if (turning > 0f) {
                    goal[TIP] = 0f;
                    then(OVER, turning, 0f, .05f);
                    then(DOWN, turning, UPRIGHT, UPRIGHT + .15f);
                }
            }
            case KICK -> {
                mix(COIL, LAUNCH, part(t, .05f, .11f));
                goal[TIP] *= Math.min(steep, 1.8f);
                falls = part(t, .5f, .8f) * part(-rise, 60f, 180f) * (1f - part(fast, 220f, 340f));
                then(DOWN, falls, 0f, 1f);
            }
            default -> {
                mix(GATHER, COCK, part(t, .05f, .1f));
                then(DRILL, u, .02f, .09f);
                then(SPREAD, u, .51f, .71f);
            }
        }
        if (kind == HOP || kind == FLIP) {
            falls = part(t, .6f, .85f) * part(-rise, 120f, 240f);
            if (falls > 0f) then(DOWN, falls, 0f, 1f);
        } else if (kind >= DASH && kind <= PUSH_LAST) {
            // Винт и сверло: тело лежит точно по линии полёта и крутится вокруг неё.
            goal[TIP] *= kind == PUSH + 1 || kind == PUSH_LAST ? steep : Math.min(steep, 1.8f);
            // Фигура закончилась и он уже падает — готовится к земле, как из прыжка.
            falls = kind == PUSH_LAST ? part(u, .71f, .97f) : part(t, .6f, .85f) * part(-rise, 60f, 180f) * (1f - part(fast, 220f, 340f));
            if (falls > 0f) for (int i = 0; i < SIZE; i++) goal[i] = lerp(goal[i], DOWN[i], falls);
        }
        if (other) mirror();
        if (plant > 0f) goal[(other ? HL : HR) + 1] -= .9f * plant;
        leftLeads = other;
    }

    /** Клонит корпус до lean вместо нарисованного наклона; руки прямые назад на высоте плеч, как в беге. */
    private void bow(float lean) {
        goal[PEL] += lean - goal[TORSO];
        goal[TORSO] = lean;
        float y = goal[HIP + 1] + 5f * ((float) Math.cos(goal[PEL]) + (float) Math.cos(lean)), z = goal[HIP + 2] + 5f * ((float) Math.sin(goal[PEL]) + (float) Math.sin(lean));
        for (int hand : new int[]{HL, HR}) {
            goal[hand] = hand == HL ? 7f : -7f;
            goal[hand + 1] = y - 1f;
            goal[hand + 2] = z - 10.2f;
        }
    }

    /** Полёт прыжка: поза идёт от скорости: вверх — вытянут, в верхней точке подобран, вниз — тянется к земле; push — ещё виден толчок. */
    private void air(float rise, float push) {
        float up = Math.max(part(rise, -15f, 95f), push), down = part(-rise, 85f, 185f) * (1f - up);
        for (int i = 0; i < SIZE; i++) goal[i] = lerp(lerp(TOP[i], DOWN[i], down), UP[i], up);
    }

    /** Поджался и вытолкнулся от облачка. */
    private void shot(float u) {
        mix(GATHER, SHOT, part(u, 0f, .045f));
    }

    /** Следующая поза: сменяет прежнюю, пока t идёт от a до b. */
    private void then(float[] pose, float t, float a, float b) {
        float k = part(t, a, b);
        for (int i = 0; i < SIZE; i++) goal[i] = lerp(goal[i], pose[i], k);
    }

    private void mix(float[] a, float[] b, float k) {
        for (int i = 0; i < SIZE; i++) goal[i] = lerp(a[i], b[i], k);
    }

    /** Та же поза, но левая сторона меняется с правой. */
    private void mirror() {
        goal[HIP] = -goal[HIP];
        for (int i : new int[]{PEL + 1, PEL + 2, TORSO + 1, TORSO + 2}) goal[i] = -goal[i];
        for (int from : new int[]{HL, FL}) for (int i = 0; i < 3; i++) {
            float left = goal[from + i], sign = i == 0 ? -1f : 1f;
            goal[from + i] = sign * goal[from + 3 + i];
            goal[from + 3 + i] = sign * left;
        }
        float left = goal[WL];
        goal[WL] = goal[WR];
        goal[WR] = left;
    }

    void spring(float h) {
        for (int i = 0; i < SIZE; i++) {
            float to = goal[i];
            // Ступни и локти без пружин, но и не прыжком: новая поза встаёт за сотую долю секунды.
            if (i >= FL && i < WL || i >= ELBOW) {
                x[i] = to;
                y[i] += (to - y[i]) * (1f - (float) Math.exp(-h * 30f));
                v[i] = 0f;
                continue;
            }
            float[] s = i < FL ? SPRING[i / 3] : i == HEAD ? SPRING_HEAD : i == TIP ? SPRING[1] : SPRING_WRIST;
            float k1 = (float) (s[1] / (Math.PI * s[0])), w = PI2 * s[0], k3 = s[2] * s[1] / w;
            float k2 = Math.max(1f / (w * w), Math.max(h * h / 2f + h * k1 / 2f, h * k1));
            float dx = (to - x[i]) / h;
            x[i] = to;
            y[i] += h * v[i];
            v[i] += h * (to + k3 * dx - y[i] - k1 * v[i]) / k2;
        }
    }

    private Vector3f vec(int ch) {
        return new Vector3f(y[ch], y[ch + 1], y[ch + 2]);
    }

    void solve() {
        Vector3f hip = vec(HIP);
        Quaternionf pq = BijuGait.euler(y[PEL], y[PEL + 1], y[PEL + 2]), tq = BijuGait.euler(y[TORSO], y[TORSO + 1], y[TORSO + 2]), hips = BijuGait.euler(0f, y[PEL + 1], y[PEL + 2]);
        // Клонится и кувыркается туда, куда летит, а смотрит, куда смотрел; в перекате разворачивается по ходу.
        Quaternionf all = new Quaternionf().rotationY(twist).rotateX(over).rotateY(twist * (face - 1f) + spin).rotateX((tilt - 1f) * y[TORSO] * .9f);
        Vector3f waist = pq.transform(new Vector3f(0f, 5f, 0f)).add(hip);
        body.bend = y[PEL] - y[TORSO];
        body.wrist = head.bend = head.wrist = 0f;
        Vector3f neck = tq.transform(new Vector3f(0f, 7f, 0f)).add(waist);
        BijuGait.put(head, all, new Vector3f(neck), BijuGait.euler(y[HEAD], ASLANT * lying, COCKED * lying));
        BijuGait.put(body, all, neck, new Quaternionf(tq));
        for (int i = 0; i < 2; i++) {
            boolean left = i == BijuGait.LEFT;
            float s = left ? 1f : -1f, flat = left == leftLeads ? plant : 0f;
            int hand = left ? HL : HR;
            Vector3f to = vec(hand);
            // Опорная ладонь стоит на земле, а не плавает на пружине.
            to.lerp(new Vector3f(goal[hand], goal[hand + 1], goal[hand + 2]), Math.max(flat, pin[i]));
            Vector3f shoulder = tq.transform(new Vector3f(5f * s, 5f, 0f)).add(waist), thigh = hips.transform(new Vector3f(1.9f * s, 0f, 0f)).add(hip);
            BijuGait.limb(arms[i], all, shoulder, to, new Vector3f(y[ELBOW] * s, y[ELBOW + 1], y[ELBOW + 2]), true, y[left ? WL : WR], flat);
            BijuGait.limb(legs[i], all, thigh, vec(left ? FL : FR), new Vector3f(.3f * s, lying, lerp(1f, .3f, lying)), false, 0f, 0f);
        }
        // Крутится вокруг середины роста, а не вокруг пояса.
        shift(new Vector3f(0f, 4f, 0f).sub(all.transform(new Vector3f(0f, 4f, 0f))));
    }

    /** Самая нижняя точка тела. */
    float low() {
        float low = Math.min(lowest(body, -4f, 4f, 0f, 12f, 2f, BijuGait.WAIST), lowest(head, -4f, 4f, -8f, 0f, 4f, 99f));
        low = Math.min(low, Math.min(lowest(arms[0], -3f, 1f, -2f, 10f, 2f, BijuGait.ELBOW), lowest(arms[1], -1f, 3f, -2f, 10f, 2f, BijuGait.ELBOW)));
        for (BijuGait.Part leg : legs) low = Math.min(low, lowest(leg, -2f, 2f, 0f, 12f, 2f, BijuGait.KNEE));
        return low;
    }

    /** На какой высоте над землёй нижний угол части: коробка x0…x1, y0…y1, ±z, согнутая в суставе joint. */
    static float lowest(BijuGait.Part p, float x0, float x1, float y0, float y1, float z, float joint) {
        float low = 99f;
        Vector3f c = new Vector3f();
        for (int i = 0; i < 8; i++) {
            float at = (i & 2) == 0 ? y0 : y1;
            c.set((i & 1) == 0 ? x0 : x1, at, (i & 4) == 0 ? -z : z);
            if (at > joint) c.sub(0f, joint, 0f).rotateX(p.bend).add(0f, joint, 0f);
            low = Math.min(low, 24f - p.at.y - p.turn.transform(c).y);
        }
        return low;
    }

    /** Плавный ход от 0 до 1, пока t идёт от a до b. */
    static float part(float t, float a, float b) {
        float k = clamp((t - a) / (b - a), 0f, 1f);
        return k * k * (3f - 2f * k);
    }

    private static float wrap(float a) {
        return a - PI2 * Math.round(a / PI2);
    }

    static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float clamp(float x, float a, float b) {
        return Math.max(a, Math.min(b, x));
    }
}
