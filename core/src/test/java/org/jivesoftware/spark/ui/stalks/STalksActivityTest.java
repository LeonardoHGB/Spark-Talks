package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.smack.packet.XmlEnvironment;
import org.jivesoftware.smack.xml.SmackXmlParser;
import org.jivesoftware.smack.xml.XmlPullParser;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class STalksActivityTest {

    @Test
    public void displayTexts() {
        assertEquals("Jogando VALORANT",
            new STalksActivity(STalksActivity.Kind.PLAYING, "VALORANT").display());
        assertEquals("Em reunião — Zoom",
            new STalksActivity(STalksActivity.Kind.MEETING, "Zoom").display());
        assertNull(STalksActivity.EMPTY.display());
        assertTrue(STalksActivity.EMPTY.isEmpty());
    }

    @Test
    public void toXmlOfActivityAndEmpty() {
        String xml = new STalksActivity(STalksActivity.Kind.PLAYING, "Dota 2").toXML((XmlEnvironment) null).toString();
        assertTrue(xml.contains("urn:stalks:activity"), xml);
        assertTrue(xml.contains("<playing>Dota 2</playing>"), xml);
        String empty = STalksActivity.EMPTY.toXML((XmlEnvironment) null).toString();
        assertTrue(empty.contains("<activity"), empty);
        assertTrue(empty.endsWith("/>"), "empty activity must serialize as a self-closed element");
    }

    @Test
    public void parseRoundTrip() throws Exception {
        STalksActivity original = new STalksActivity(STalksActivity.Kind.MEETING, "Microsoft Teams");
        STalksActivity parsed = parse(original.toXML((XmlEnvironment) null).toString());
        assertEquals(original, parsed);
    }

    @Test
    public void parseEmptyElement() throws Exception {
        STalksActivity parsed = parse("<activity xmlns='urn:stalks:activity'/>");
        assertTrue(parsed.isEmpty());
    }

    @Test
    public void parseIgnoresUnknownChildren() throws Exception {
        STalksActivity parsed = parse(
            "<activity xmlns='urn:stalks:activity'><future>x</future><playing>CS2</playing></activity>");
        assertEquals(STalksActivity.Kind.PLAYING, parsed.getKind());
        assertEquals("CS2", parsed.getApp());
    }

    private static STalksActivity parse(String xml) throws Exception {
        XmlPullParser parser = SmackXmlParser.newXmlParser(new StringReader(xml));
        while (parser.getEventType() != XmlPullParser.Event.START_ELEMENT) {
            parser.next();
        }
        return new STalksActivity.Provider().parse(parser, parser.getDepth(), null, null);
    }
}
