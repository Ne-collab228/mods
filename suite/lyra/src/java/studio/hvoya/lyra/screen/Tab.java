package studio.hvoya.lyra.screen;

/** Правая часть плеера. */
abstract class Tab {
    abstract void draw(PlayerScreen screen, int x, int y, int w, int h);

    /** Игрок крутил колесо на этой вкладке. */
    void scrolled() {
    }
}
