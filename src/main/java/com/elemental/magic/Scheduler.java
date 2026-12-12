package com.elemental.magic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Простейший планировщик задач "через N тиков" (для анимаций способностей). */
public final class Scheduler {
    private static final class Task {
        int delay; final Runnable run;
        Task(int d, Runnable r) { delay = d; run = r; }
    }
    private static final List<Task> TASKS = new ArrayList<>();

    public static void later(int ticks, Runnable r) { TASKS.add(new Task(ticks, r)); }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            List<Task> due = new ArrayList<>();
            Iterator<Task> it = TASKS.iterator();
            while (it.hasNext()) {
                Task t = it.next();
                if (t.delay-- <= 0) { due.add(t); it.remove(); }
            }
            for (Task t : due) {
                try { t.run.run(); } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }
}
