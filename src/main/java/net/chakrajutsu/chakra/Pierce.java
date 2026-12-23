package net.chakrajutsu.chakra;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Удар насквозь (хозяин 23.12, 0.9.0.8): рывок к противнику с ЛКМ при заряженном Кабане бьёт и пролетает сквозь цель, не теряя скорости.
 * Птица для него не нужна: прицел даёт Кабан, Птица только удлиняет рывок (AimJump.sight). Здесь — где выйти за целью.
 */
public final class Pierce {
    /** Насколько дальше бока цели встаёт пролетевший (блоки). */
    public static final double PAST = 0.3;
    /** Шаг проверки пути сквозь цель (блоки). */
    private static final double STEP = 0.25;

    /**
     * Куда выйти за целью шириной width, стоящей в target, если летел из at по way: по ту сторону, на той же высоте. Путь проверяется
     * по блокам (мобы не мешают, сквозь них и летит); упрётся в блок — null, тогда встаёт перед целью, как без Кабана.
     */
    public static Vec3 exit(Level level, Entity self, Vec3 at, Vec3 target, double width, Vec3 way) {
        Vec3 flat = new Vec3(way.x, 0, way.z);
        if (flat.lengthSqr() < 1.0E-6) flat = new Vec3(target.x - at.x, 0, target.z - at.z);
        if (flat.lengthSqr() < 1.0E-6) return null;
        Vec3 dir = flat.normalize();
        Vec3 out = new Vec3(target.x, at.y, target.z).add(dir.scale(width / 2 + self.getBbWidth() / 2 + PAST));
        Vec3 path = out.subtract(at);
        double length = path.length();
        for (double d = 0; d <= length + 1.0E-6; d += STEP) {
            Vec3 pt = at.add(path.scale(Math.min(1, d / Math.max(length, 1.0E-6))));
            if (!level.noCollision(self, self.getDimensions(self.getPose()).makeBoundingBox(pt).deflate(0.01))) return null;
        }
        return level.noCollision(self, self.getDimensions(self.getPose()).makeBoundingBox(out).deflate(0.01)) ? out : null;
    }

    /** Даль рывка насквозь: базовая (от ног) × доля от Птицы (sight: без неё короче, с полной — вся). */
    public static double reach(double base, double sight) {
        return base * sight;
    }

    private Pierce() {}
}