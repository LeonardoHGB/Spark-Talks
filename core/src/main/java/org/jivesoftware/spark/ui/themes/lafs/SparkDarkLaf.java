/*
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.themes.lafs;

import com.formdev.flatlaf.FlatDarkLaf;

/**
 * Dark Look and Feel for Spark, using the STalks brand accents (cyan #009BDB / navy #014694)
 * over a Discord-like dark base. Companion properties: {@code SparkDarkLaf.properties}.
 */
public class SparkDarkLaf extends FlatDarkLaf {

    public static boolean setup() {
        return setup(new SparkDarkLaf());
    }

    @Override
    public String getName() {
        return "SparkDarkLaf";
    }

    @Override
    public String getDescription() {
        return "SparkDarkLaf Look and Feel";
    }
}
