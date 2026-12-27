package studio.hvoya.farmer;

import net.minecraft.core.BlockPos;

/** Прямоугольный участок в конкретном мире. Углы — это блоки земли, растения стоят на блок выше. */
public record Zone(String world, int x1, int y1, int z1, int x2, int y2, int z2, String scheme, boolean rotated) {
    public static Zone of(String world, BlockPos a, BlockPos b, String scheme) {
        return new Zone(world, Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()),
                scheme, false);
    }

    public boolean contains(String inWorld, BlockPos plant) {
        return world.equals(inWorld)
                && plant.getX() >= x1 && plant.getX() <= x2
                && plant.getZ() >= z1 && plant.getZ() <= z2
                && plant.getY() > y1 && plant.getY() <= y2 + 1;
    }

    /** Узор отсчитывается от угла с наименьшими координатами; поворот меняет оси местами. */
    public Plant plantAt(Scheme pattern, BlockPos pos) {
        int x = pos.getX() - x1;
        int z = pos.getZ() - z1;
        return rotated ? pattern.at(z, x) : pattern.at(x, z);
    }

    public Zone withScheme(String id) {
        return new Zone(world, x1, y1, z1, x2, y2, z2, id, rotated);
    }

    public Zone turned() {
        return new Zone(world, x1, y1, z1, x2, y2, z2, scheme, !rotated);
    }
}
