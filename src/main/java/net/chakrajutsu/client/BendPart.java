package net.chakrajutsu.client;

/** Часть модели, которая гнётся в суставе (локоть, колено). Любую ModelPart можно привести к этому (ModelPartMixin). */
public interface BendPart {
    /** Согнуть на angle (радианы) на высоте at от шарнира части (единицы модели, вниз). */
    void chakrajutsu$bend(float angle, float at);

    float chakrajutsu$bendAngle();

    float chakrajutsu$bendAt();
}