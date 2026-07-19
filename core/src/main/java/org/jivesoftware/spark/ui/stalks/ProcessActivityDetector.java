/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.spark.util.log.Log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Detects what the user is doing by watching running processes (pure Java via {@link ProcessHandle},
 * so it works on Windows, macOS and Linux — no JNA needed). A built-in map of well-known executables
 * translates to a {@link STalksActivity}: games become "Jogando X" and meeting apps become
 * "Em reunião — X" (meetings win over games). Polls on a daemon thread and notifies on change.
 */
public class ProcessActivityDetector {

    public interface Listener {
        /** Invoked on a background thread when the detected activity changes; never null (EMPTY = nothing). */
        void onActivityChanged(STalksActivity activity);
    }

    private static final long POLL_MS = 10_000;
    private static final Map<String, STalksActivity> KNOWN = buildKnown();

    private final Listener listener;
    private volatile boolean running;
    private Thread thread;
    private STalksActivity last;

    public ProcessActivityDetector(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        running = true;
        thread = new Thread(this::loop, "stalks-activity-detector");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void loop() {
        while (running) {
            try {
                STalksActivity activity = detect();
                if (!Objects.equals(activity, last)) {
                    last = activity;
                    try {
                        listener.onActivityChanged(activity);
                    } catch (Exception e) {
                        Log.warning("ProcessActivityDetector: listener failed", e);
                    }
                }
            } catch (Throwable t) {
                // Never let a scan failure kill the loop.
                Log.debug("ProcessActivityDetector: scan failed: " + t);
            }
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private STalksActivity detect() {
        Collection<String> commands = new ArrayList<>();
        ProcessHandle.allProcesses().forEach(process -> {
            String command = process.info().command().orElse(null);
            if (command != null) {
                commands.add(command);
            }
        });
        return match(commands);
    }

    /**
     * Finds the best activity for a set of process command paths.
     * Meetings outrank games; returns {@link STalksActivity#EMPTY} when nothing matches.
     */
    static STalksActivity match(Collection<String> commands) {
        STalksActivity game = null;
        for (String command : commands) {
            STalksActivity found = KNOWN.get(baseName(command));
            if (found == null) {
                continue;
            }
            if (found.getKind() == STalksActivity.Kind.MEETING) {
                return found;
            }
            if (game == null) {
                game = found;
            }
        }
        return game != null ? game : STalksActivity.EMPTY;
    }

    /** "C:\Games\VALORANT-Win64-Shipping.exe" → "valorant-win64-shipping". */
    static String baseName(String command) {
        if (command == null) {
            return "";
        }
        String name = command;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.toLowerCase();
        if (name.endsWith(".exe")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
    }

    private static Map<String, STalksActivity> buildKnown() {
        Map<String, STalksActivity> map = new HashMap<>();
        // Meetings (win over games)
        meeting(map, "Zoom", "zoom");
        meeting(map, "Microsoft Teams", "teams", "ms-teams");
        meeting(map, "Webex", "webex", "atmgr", "ciscocollabhost");
        meeting(map, "Google Meet", "googlemeet");
        // Games
        game(map, "VALORANT", "valorant", "valorant-win64-shipping");
        game(map, "League of Legends", "league of legends", "leagueclient");
        game(map, "Counter-Strike 2", "cs2");
        game(map, "Dota 2", "dota2");
        game(map, "Fortnite", "fortniteclient-win64-shipping");
        game(map, "Apex Legends", "r5apex", "r5apex_dx12");
        game(map, "Rocket League", "rocketleague");
        game(map, "GTA V", "gta5", "gtav");
        game(map, "Minecraft", "minecraft.windows");
        game(map, "Overwatch 2", "overwatch");
        game(map, "World of Warcraft", "wow", "wowclassic");
        game(map, "Elden Ring", "eldenring");
        game(map, "The Sims 4", "ts4_x64");
        game(map, "EA SPORTS FC 25", "fc25");
        game(map, "Roblox", "robloxplayerbeta");
        game(map, "Genshin Impact", "genshinimpact");
        return map;
    }

    private static void game(Map<String, STalksActivity> map, String name, String... exes) {
        put(map, new STalksActivity(STalksActivity.Kind.PLAYING, name), exes);
    }

    private static void meeting(Map<String, STalksActivity> map, String name, String... exes) {
        put(map, new STalksActivity(STalksActivity.Kind.MEETING, name), exes);
    }

    private static void put(Map<String, STalksActivity> map, STalksActivity activity, String... exes) {
        for (String exe : exes) {
            map.put(exe, activity);
        }
    }
}
