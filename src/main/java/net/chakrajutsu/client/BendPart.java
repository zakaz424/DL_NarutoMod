package net.chakrajutsu.client;

/** Часть модели, которая гнётся в суставе (локоть, колено). Любую ModelPart можно привести к этому (ModelPartMixin). */
public interface BendPart {
    /** Согнуть на angle (радианы) на высоте at от шарнира части (единицы модели, вниз). */
    void chakrajutsu$bend(float angle, float at);

    float chakrajutsu$bendAngle();

    float chakrajutsu$bendAt();

    /**
     * Сустав цельными кубиками, как в медитации: половины не режутся клином, а заходят друг за друга на over.
     * wrist и wristAt — второй такой же сгиб ниже (запястье); wristAt = 0 — его нет.
     */
    void chakrajutsu$cubes(float angle, float at, float over, float wrist, float wristAt);

    /** Насколько половины заходят друг за друга; 0 — сустав не из кубиков. */
    float chakrajutsu$over();

    float chakrajutsu$wrist();

    float chakrajutsu$wristAt();
}