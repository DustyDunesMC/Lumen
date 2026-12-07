package net.dustydunes.lumen.view;

/**
 * One player's own settings for views, which replace upstream's {@code /mcgui fov} and {@code /mcgui pointer}. Lumen keeps
 * them for as long as it runs; a host that wants them across restarts stores them itself and sets them again. Taken up
 * by the next view the player opens. Safe from any thread.
 */
public final class PlayerSettings {

    private volatile int fov = 70;

    private volatile double pointerSpeed = 1;

    private volatile double mouseStep = Double.NaN;

    /**
     * The player's FOV setting, which the server cannot read: what a fullscreen view is placed for. 70 until set.
     */
    public int fov() {
        return this.fov;
    }

    /**
     * @param fov 30 to 110, as the game's own setting.
     * @throws IllegalArgumentException outside that.
     */
    public PlayerSettings fov(int fov) {
        if (fov < 30 || fov > 110) throw new IllegalArgumentException("A FOV is 30 to 110: " + fov);

        this.fov = fov;
        return this;
    }

    /**
     * The player's own pointer speed, a multiple of the server's ({@code Lumen.Builder.pointerSpeed}). 1 until set.
     */
    public double pointerSpeed() {
        return this.pointerSpeed;
    }

    /**
     * @param pointerSpeed 0.25 to 4.
     * @throws IllegalArgumentException outside that.
     */
    public PlayerSettings pointerSpeed(double pointerSpeed) {
        if (pointerSpeed < 0.25 || pointerSpeed > 4) throw new IllegalArgumentException("A pointer speed is 0.25 to 4: " + pointerSpeed);

        this.pointerSpeed = pointerSpeed;
        return this;
    }

    /**
     * The degrees one count of the player's mouse turns them by, as Lumen learned it from their turning, or NaN while
     * not known. Lumen learns it by itself; a host may give it one it stored.
     */
    public double mouseStep() {
        return this.mouseStep;
    }

    public PlayerSettings mouseStep(double mouseStep) {
        this.mouseStep = mouseStep;
        return this;
    }
}
