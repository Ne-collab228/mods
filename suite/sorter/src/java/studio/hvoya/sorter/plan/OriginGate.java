package studio.hvoya.sorter.plan;

import java.util.Objects;

/**
 * Решает, настоящее ли хранилище открылось. Меню серверных плагинов выглядят так же, как сундук, а щелчок в них
 * может что-то купить или запустить. Поэтому окну верят, только если игрок только что сам открыл хранилище:
 * его последнее действие — щелчок по нему, времени прошло мало, и окно совпадает с тем, по чему щёлкнули.
 */
public final class OriginGate {
    public enum Source {
        CHEST, BARREL, ENDER_CHEST, SHULKER_BOX,
        /** Вагонетка или лодка с сундуком, по которой щёлкнули. */
        ENTITY,
        /** Лодка или плот с сундуком, в которых игрок сидит и нажал клавишу инвентаря. */
        VEHICLE
    }

    /** Сколько ждём окно после щелчка, мс. */
    public static final long WINDOW = 2500;

    /** Столько окон подряд можно ждать от одного и того же хранилища. */
    private static final int MAX_PENDING = 3;

    private Source source;
    private int slots;
    /** Сколько щелчков по этому хранилищу ещё не получили своё окно. */
    private int pending;
    /** Для вагонетки и лодки: ключ перевода её названия или null, если название дано игроком. */
    private String own;
    private long time;
    /** Каким по порядку внутри щелчка был прошлый вызов игры. */
    private int step;

    private Object menu;
    private boolean trusted;

    /**
     * Порядковый номер вызова игры внутри одного щелчка: сначала основная рука, потом вторая, а у сущности
     * в каждой руке сначала interactAt, потом interact. Номер растёт только в пределах одного щелчка.
     *
     * @param at это interactAt
     */
    public static int step(boolean offhand, boolean at) {
        return (offhand ? 2 : 0) + (at ? 0 : 1);
    }

    /**
     * Игрок щёлкнул по хранилищу. С задержкой сети можно успеть щёлкнуть дважды, и сервер откроет два окна
     * подряд: второе заменит первое, и оно тоже настоящее.
     *
     * @param size сколько в нём должно быть ячеек
     */
    public void storage(Source what, int size, long now) {
        storage(what, size, null, now);
    }

    public void storage(Source what, int size, int call, long now) {
        storage(what, size, null, call, now);
    }

    /**
     * То же для вагонетки и лодки: название окна — это название самой сущности, а ключи у них разные
     * в разных версиях и у разного дерева, поэтому ключ спрашивают у неё.
     */
    public void storage(Source what, int size, String title, long now) {
        storage(what, size, title, step(false, false), now);
    }

    /**
     * @param call {@link #step} этого вызова. Вызов с номером больше прошлого — тот же щелчок, иначе новый.
     *             По времени это не различить: после заминки игра разбирает накопленные щелчки за миллисекунды.
     */
    public void storage(Source what, int size, String title, int call, long now) {
        if (pending > 0 && what == source && size == slots && Objects.equals(title, own) && now - time <= WINDOW) {
            // Вторая рука или второй метод того же щелчка — не новый щелчок.
            if (call <= step) pending = Math.min(pending + 1, MAX_PENDING);
        } else {
            pending = 1;
        }
        source = what;
        slots = size;
        own = title;
        time = now;
        step = call;
    }

    /** Любое другое действие: щелчок не по хранилищу, удар, команда, чат, закрытое окно. */
    public void other() {
        pending = 0;
    }

    /** Вышли из мира. */
    public void clear() {
        pending = 0;
        menu = null;
        trusted = false;
    }

    /**
     * Открылось серверное окно. Один щелчок по хранилищу годится на одно окно.
     *
     * @param opened     само меню: про то же самое меню ответ не меняется
     * @param shulker    это меню шалкера, а не сундука
     * @param size       сколько ячеек в окне, не считая инвентаря игрока
     * @param titleKey   ключ перевода заголовка или null, если заголовок — просто текст
     * @param riding     игрок сидит верхом или в лодке
     * @param allowNamed верить ли окнам с собственным названием
     */
    public void open(Object opened, boolean shulker, int size, String titleKey, boolean riding, boolean allowNamed,
            long now) {
        if (opened == menu) return;
        menu = opened;
        trusted = pending > 0 && now - time >= 0 && now - time <= WINDOW
                && shulker == (source == Source.SHULKER_BOX)
                && size == slots
                // Щёлкнули по лодке и сели в неё — значит, сундук не открывали.
                && !(source == Source.ENTITY && riding)
                && !(source == Source.VEHICLE && !riding)
                && (titleKey == null ? allowNamed : matches(titleKey));
        pending = trusted ? pending - 1 : 0;
    }

    public boolean trusts(Object asked) {
        return asked == menu && trusted;
    }

    private boolean matches(String key) {
        return switch (source) {
            case CHEST -> key.equals("container.chest") || key.equals("container.chestDouble")
                    || key.startsWith("block.minecraft.") && key.endsWith("copper_chest");
            case BARREL -> key.equals("container.barrel");
            case ENDER_CHEST -> key.equals("container.enderchest");
            case SHULKER_BOX -> key.equals("container.shulkerBox");
            case ENTITY, VEHICLE -> key.equals(own);
        };
    }
}
