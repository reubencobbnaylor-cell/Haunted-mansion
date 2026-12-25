package com.hollowmanor;

import java.util.ArrayList;
import java.util.List;

/** Run something a number of ticks from now (server thread). */
public final class Scheduler {
    private static final class Task {
        int left;
        Runnable run;
    }

    private static final List<Task> TASKS = new ArrayList<>();

    private Scheduler() {
    }

    public static void later(int ticks, Runnable run) {
        Task t = new Task();
        t.left = Math.max(1, ticks);
        t.run = run;
        TASKS.add(t);
    }

    public static void tick() {
        if (TASKS.isEmpty()) {
            return;
        }
        List<Task> due = new ArrayList<>();
        for (Task t : TASKS) {
            if (--t.left <= 0) {
                due.add(t);
            }
        }
        TASKS.removeAll(due);
        for (Task t : due) {
            try {
                t.run.run();
            } catch (RuntimeException ignored) {
                // a haunt that fails must never take the server down
            }
        }
    }
}
