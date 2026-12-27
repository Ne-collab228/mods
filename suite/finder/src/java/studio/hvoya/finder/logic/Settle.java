package studio.hvoya.finder.logic;

/** После входа в мир и переноса чанки приходят не сразу: пока их ждём, блокам не верим. */
public class Settle {
    public static final int WAIT = 200;
    private static final double JUMP = 32;

    private Object level;
    private double x, y, z;
    private long since;

    /** Зовётся каждый тик. false — мир ещё устраивается. */
    public boolean ready(Object current, double px, double py, double pz, long tick) {
        boolean moved = current != level
                || Math.abs(px - x) > JUMP || Math.abs(py - y) > JUMP * 4 || Math.abs(pz - z) > JUMP;
        level = current;
        x = px;
        y = py;
        z = pz;
        if (moved) since = tick;
        return tick - since >= WAIT;
    }
}
