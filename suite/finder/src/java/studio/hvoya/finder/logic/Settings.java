package studio.hvoya.finder.logic;

/** Настройки мода, лежат в config/hvoya_finder.json. */
public class Settings {
    /** Секунды подсветки; 0 — пока не выключат. */
    public int highlightSeconds = 30;
    /** Цвет подсветки, 0xRRGGBB. */
    public int color = 0x4FB36A;
    /** Радиус поиска в блоках; 0 — весь мир. */
    public int radius = 0;
    public boolean highlightSlots = true;
    public boolean remember = true;
    /** Запоминать на серверах сундуки со своим названием (их не отличить от меню плагина). */
    public boolean namedOnServers = false;

    public void clean() {
        highlightSeconds = Math.max(0, Math.min(600, highlightSeconds));
        radius = Math.max(0, Math.min(10000, radius));
        color &= 0xFFFFFF;
    }
}
