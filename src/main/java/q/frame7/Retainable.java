package q.frame7;

public interface Retainable {
    byte NONE = 0;
    byte WAITING = 1;
    byte DRAWN = 2;

    byte frame7$state();

    void frame7$state(byte state);

    long frame7$restUntil();

    void frame7$restUntil(long tick);

    byte frame7$restless();

    void frame7$restless(byte times);
}
