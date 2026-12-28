package studio.hvoya.farmer;

import java.util.Arrays;
import java.util.List;

/**
 * Клавиши ходьбы, которые нажимает мод: помнит, что нажал сам, и отличает это от рук игрока.
 * Клавишу, которую держит игрок, не трогает. Про игру ничего не знает.
 */
final class Legs {
    interface Key {
        boolean isDown();

        void setDown(boolean down);

        /** Было ли нажатие пальцем: свои setDown сюда не попадают. */
        boolean consumeClick();
    }

    private final class Held {
        final Key key;
        boolean own;
        boolean user;

        Held(Key key) {
            this.key = key;
        }

        void scan() {
            boolean clicked = false;
            while (key.consumeClick()) clicked = true;
            if (clicked) touched = true;
            // Нажата, а мы не нажимали, или по ней щёлкнули: держит игрок, пока не отпустит.
            user = key.isDown() && (user || clicked || !own);
            if (user) own = false;
        }

        void press(boolean down) {
            scan();
            if (user) return;
            if (down || own) key.setDown(down);
            own = down;
        }
    }

    private final Held forward;
    private final Held jump;
    private final List<Key> others;
    private boolean touched;

    /** others — клавиши, которые мод сам никогда не жмёт: назад, вбок, присесть. */
    Legs(Key forward, Key jump, Key... others) {
        this.forward = new Held(forward);
        this.jump = new Held(jump);
        this.others = Arrays.asList(others);
    }

    void press(boolean forwardDown, boolean jumpDown) {
        forward.press(forwardDown);
        jump.press(jumpDown);
    }

    void release() {
        press(false, false);
    }

    /** Игрок сам жмёт клавиши движения. Вызывать каждый тик: короткие нажатия запоминает сама игра. */
    boolean userSteers() {
        forward.scan();
        jump.scan();
        boolean steers = touched || forward.user || jump.user;
        for (Key key : others) {
            // Щелчок ловит и нажатие короче тика.
            while (key.consumeClick()) steers = true;
            steers |= key.isDown();
        }
        touched = false;
        return steers;
    }
}
