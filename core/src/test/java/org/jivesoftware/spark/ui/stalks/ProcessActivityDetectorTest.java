package org.jivesoftware.spark.ui.stalks;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ProcessActivityDetectorTest {

    @Test
    public void baseNameStripsPathAndExtension() {
        assertEquals("valorant-win64-shipping",
            ProcessActivityDetector.baseName("C:\\Riot Games\\VALORANT\\live\\VALORANT-Win64-Shipping.exe"));
        assertEquals("zoom", ProcessActivityDetector.baseName("/usr/bin/zoom"));
        assertEquals("cs2", ProcessActivityDetector.baseName("cs2.exe"));
        assertEquals("", ProcessActivityDetector.baseName(null));
    }

    @Test
    public void matchesKnownGame() {
        STalksActivity activity = ProcessActivityDetector.match(List.of(
            "C:\\Windows\\explorer.exe",
            "C:\\Riot Games\\VALORANT\\live\\VALORANT-Win64-Shipping.exe"));
        assertEquals(STalksActivity.Kind.PLAYING, activity.getKind());
        assertEquals("VALORANT", activity.getApp());
        assertEquals("Jogando VALORANT", activity.display());
    }

    @Test
    public void meetingOutranksGame() {
        STalksActivity activity = ProcessActivityDetector.match(List.of(
            "C:\\Riot Games\\VALORANT\\live\\VALORANT-Win64-Shipping.exe",
            "C:\\Users\\x\\AppData\\Roaming\\Zoom\\bin\\Zoom.exe"));
        assertEquals(STalksActivity.Kind.MEETING, activity.getKind());
        assertEquals("Zoom", activity.getApp());
        assertEquals("Em reunião — Zoom", activity.display());
    }

    @Test
    public void noMatchIsEmpty() {
        STalksActivity activity = ProcessActivityDetector.match(List.of(
            "C:\\Windows\\explorer.exe", "C:\\Program Files\\Notepad++\\notepad++.exe"));
        assertTrue(activity.isEmpty());
        assertEquals(STalksActivity.EMPTY, activity);
    }
}
