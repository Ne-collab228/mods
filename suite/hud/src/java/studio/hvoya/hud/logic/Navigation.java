package studio.hvoya.hud.logic;

/** Стороны света и пересчёт координат между обычным миром и Адом. */
public final class Navigation {
    /** Ключи сторон света по порядку поворота: при yaw 0 игрок смотрит на юг. */
    private static final String[] SIDES = {"south", "west", "north", "east"};
    private static final String[] AXES = {"+Z", "-X", "-Z", "+X"};

    private Navigation() {
    }

    private static int quarter(float yaw) {
        return Math.floorMod((int) Math.floor(yaw / 90.0 + 0.5), 4);
    }

    public static String side(float yaw) {
        return SIDES[quarter(yaw)];
    }

    public static String axis(float yaw) {
        return AXES[quarter(yaw)];
    }

    /** Блок в Аду, соответствующий координате обычного мира. */
    public static long toNether(double overworld) {
        return (long) Math.floor(overworld / 8);
    }

    public static long toOverworld(double nether) {
        return (long) Math.floor(nether * 8);
    }
}
