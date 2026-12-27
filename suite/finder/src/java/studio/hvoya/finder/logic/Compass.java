package studio.hvoya.finder.logic;

/** Стрелка на цель относительно взгляда игрока. */
public final class Compass {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private Compass() {
    }

    /** yaw — поворот игрока как в игре: 0 смотрит на +Z, 90 — на -X. */
    public static String arrow(double yaw, double dx, double dz) {
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        return ARROWS[Math.floorMod((int) Math.round((target - yaw) / 45), 8)];
    }
}
