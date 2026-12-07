package net.dustydunes.lumen.examples.lobby;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pretend minigame servers whose player counts drift: something for a shared server list to show. A real network would
 * ask its servers instead. Read and changed from one thread at a time.
 */
public final class Lobby {

    private final List<Game> games = List.of(
            new Game("Bounty Hunt", "Teams of four", 16),
            new Game("Horse Race", "Every rider for themselves", 12),
            new Game("Poker Table", "Five card draw", 6),
            new Game("Duel at Noon", "One on one", 2),
            new Game("Gold Rush", "Teams of two", 20)
    );

    private final int[] players = {9, 4, 6, 1, 13};

    private final Random random = new Random();

    public List<Game> games() {
        return this.games;
    }

    public int players(int game) {
        return this.players[game];
    }

    public int online() {
        int total = 0;
        for (int count : this.players) total += count;
        return total;
    }

    public Status status(int game) {
        int max = this.games.get(game).max();
        if (this.players[game] >= max) return Status.FULL;
        if (this.players[game] * 4 >= max * 3) return Status.STARTING;
        return Status.OPEN;
    }

    /**
     * A few seconds pass: some players join and some leave. Returns the games whose counts changed.
     */
    public List<Integer> drift() {
        List<Integer> changed = new ArrayList<>();
        for (int i = 0; i < this.games.size(); i++) {
            if (this.random.nextInt(3) != 0) continue;

            int before = this.players[i];
            int step = this.random.nextInt(5) - 2;
            this.players[i] = Math.max(0, Math.min(this.games.get(i).max(), before + step));
            if (this.players[i] != before) changed.add(i);
        }
        return changed;
    }

    public record Game(String name, String mode, int max) {
    }

    public enum Status {
        OPEN,
        STARTING,
        FULL
    }
}
