/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Date/time helpers for the STalks chat UI: relative timestamps ("Hoje às 14:32"),
 * day separator labels and message-grouping rules. Pure logic, no Swing.
 */
final class STalksTimes {

    /** Messages from the same author within this window collapse into one visual group. */
    static final long GROUP_GAP_MS = 7 * 60 * 1000L;

    private static final Locale PT_BR = new Locale("pt", "BR");

    private STalksTimes() {
    }

    /** "Hoje às 14:32", "Ontem às 09:10" or "18/07/2026 14:32". */
    static String relative(Date date, Date now) {
        String time = new SimpleDateFormat("HH:mm", PT_BR).format(date);
        if (sameDay(date, now)) {
            return "Hoje às " + time;
        }
        if (isYesterday(date, now)) {
            return "Ontem às " + time;
        }
        return new SimpleDateFormat("dd/MM/yyyy", PT_BR).format(date) + " " + time;
    }

    /** Short time ("14:32") for grouped/continuation rows. */
    static String time(Date date) {
        return new SimpleDateFormat("HH:mm", PT_BR).format(date);
    }

    /** Day separator label: "Hoje", "Ontem" or "18 de julho de 2026". */
    static String dayLabel(Date date, Date now) {
        if (sameDay(date, now)) {
            return "Hoje";
        }
        if (isYesterday(date, now)) {
            return "Ontem";
        }
        return new SimpleDateFormat("d 'de' MMMM 'de' yyyy", PT_BR).format(date);
    }

    static boolean sameDay(Date a, Date b) {
        Calendar ca = Calendar.getInstance();
        Calendar cb = Calendar.getInstance();
        ca.setTime(a);
        cb.setTime(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
            && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
    }

    static boolean isYesterday(Date date, Date now) {
        Calendar c = Calendar.getInstance();
        c.setTime(now);
        c.add(Calendar.DAY_OF_YEAR, -1);
        return sameDay(date, c.getTime());
    }

    /** True when a message can join the previous one's group (same day, small gap). */
    static boolean groupable(Date previous, Date next) {
        if (previous == null || next == null) {
            return false;
        }
        long gap = next.getTime() - previous.getTime();
        return gap >= 0 && gap <= GROUP_GAP_MS && sameDay(previous, next);
    }
}
