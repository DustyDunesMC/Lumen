package net.dustydunes.lumen.view;

/**
 * Why a view closed.
 */
public enum CloseReason {
    /**
     * The player sneaked to get up.
     */
    PLAYER,
    /**
     * Something called {@link View#close()}, or another view replaced this one.
     */
    CLOSED,
    /**
     * The player left, died, joined another instance, was teleported away or was hurt.
     */
    INTERRUPTED,
    /**
     * Lumen is closing.
     */
    SHUTDOWN
}
