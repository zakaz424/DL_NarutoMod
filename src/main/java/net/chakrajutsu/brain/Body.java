package net.chakrajutsu.brain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Тело, которым управляет мозг (Brain): теневой клон сейчас, NPC потом. Мозг не знает, кто он, — только то, что тело умеет.
 */
public interface Body {
    LivingEntity self();

    /** Ведущий (хозяин клона, командир NPC) или null. */
    LivingEntity leader();

    /** Номер в строю среди тех, кто идёт за тем же ведущим. */
    int slot();

    int slots();

    Order order();

    /** Мозг сам сменил приказ (окружение кончилось — снова охрана). */
    void reorder(Order o);

    /** Можно ли ему применять техники (пока клон техник не применяет — поле на будущее). */
    boolean jutsuAllowed();

    void moveTo(Vec3 to, double speed);

    void stop();

    void attack(LivingEntity target);

    void lookAt(LivingEntity target);

    /** Остальные с тем же приказом у того же ведущего, по номеру в строю (сам — тоже в списке). */
    default java.util.List<LivingEntity> mates() { return java.util.List.of(self()); }

    /** Присесть (засада) или встать. */
    default void crouch(boolean on) {}
}