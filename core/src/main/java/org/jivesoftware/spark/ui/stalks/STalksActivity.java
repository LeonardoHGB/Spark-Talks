/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.smack.XMPPConnection;
import org.jivesoftware.smack.packet.ExtensionElement;
import org.jivesoftware.smack.packet.XmlEnvironment;
import org.jivesoftware.smack.provider.ExtensionElementProvider;
import org.jivesoftware.smack.provider.ProviderManager;
import org.jivesoftware.smack.util.XmlStringBuilder;
import org.jivesoftware.smack.xml.XmlPullParser;
import org.jivesoftware.smack.xml.XmlPullParserException;
import org.jivesoftware.smackx.pep.PepEventListener;
import org.jivesoftware.smackx.pep.PepManager;
import org.jivesoftware.smackx.pubsub.PayloadItem;
import org.jxmpp.JxmppContext;

import java.io.IOException;
import java.util.Objects;

/**
 * STalks rich presence ("Jogando Valorant", "Em reunião — Zoom") shared between STalks clients
 * over PEP (XEP-0163), the same transport used for the Spotify User Tune. The payload is a small
 * custom element: {@code <activity xmlns="urn:stalks:activity"><playing>Valorant</playing></activity>};
 * an empty {@code <activity/>} clears the activity.
 */
public final class STalksActivity implements ExtensionElement {

    public static final String NAMESPACE = "urn:stalks:activity";
    public static final String ELEMENT = "activity";
    /** Published to signal "no activity". */
    public static final STalksActivity EMPTY = new STalksActivity(null, null);

    public enum Kind {
        PLAYING("playing"),
        MEETING("meeting");

        final String tag;

        Kind(String tag) {
            this.tag = tag;
        }

        static Kind fromTag(String tag) {
            for (Kind kind : values()) {
                if (kind.tag.equals(tag)) {
                    return kind;
                }
            }
            return null;
        }
    }

    private final Kind kind;
    private final String app;

    public STalksActivity(Kind kind, String app) {
        this.kind = kind;
        this.app = app;
    }

    public Kind getKind() {
        return kind;
    }

    /** The app/game name, or null when this is the empty (cleared) activity. */
    public String getApp() {
        return app;
    }

    public boolean isEmpty() {
        return kind == null || app == null || app.isBlank();
    }

    /** Display text like "Jogando Valorant" or "Em reunião — Zoom", or null when empty. */
    public String display() {
        if (isEmpty()) {
            return null;
        }
        if (kind == Kind.MEETING) {
            return "Em reunião — " + app;
        }
        return "Jogando " + app;
    }

    @Override
    public String getNamespace() {
        return NAMESPACE;
    }

    @Override
    public String getElementName() {
        return ELEMENT;
    }

    @Override
    public XmlStringBuilder toXML(XmlEnvironment xmlEnvironment) {
        XmlStringBuilder xml = new XmlStringBuilder(this);
        if (isEmpty()) {
            return xml.closeEmptyElement();
        }
        xml.rightAngleBracket();
        xml.element(kind.tag, app);
        return xml.closeElement(getElementName());
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof STalksActivity)) {
            return false;
        }
        STalksActivity other = (STalksActivity) o;
        return kind == other.kind && Objects.equals(app, other.app);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, app);
    }

    @Override
    public String toString() {
        return isEmpty() ? "STalksActivity[empty]" : "STalksActivity[" + kind + " " + app + "]";
    }

    // ---- provider + PEP plumbing ----

    public static final class Provider extends ExtensionElementProvider<STalksActivity> {
        @Override
        public STalksActivity parse(XmlPullParser parser, int initialDepth, XmlEnvironment xmlEnvironment,
                                    JxmppContext jxmppContext) throws XmlPullParserException, IOException {
            Kind kind = null;
            String app = null;
            while (true) {
                XmlPullParser.Event event = parser.next();
                if (event == XmlPullParser.Event.START_ELEMENT) {
                    Kind parsed = Kind.fromTag(parser.getName());
                    if (parsed != null) {
                        kind = parsed;
                        app = parser.nextText();
                    }
                } else if (event == XmlPullParser.Event.END_ELEMENT && parser.getDepth() == initialDepth) {
                    break;
                }
            }
            if (kind == null || app == null || app.isBlank()) {
                return EMPTY;
            }
            return new STalksActivity(kind, app.trim());
        }
    }

    /** Registers the parsing provider; call once before any activity can be received. */
    public static void registerProvider() {
        ProviderManager.addExtensionProvider(ELEMENT, NAMESPACE, new Provider());
    }

    /** Publishes this client's current activity (or {@link #EMPTY} to clear it). */
    public static void publish(XMPPConnection connection, STalksActivity activity) throws Exception {
        PepManager.getInstanceFor(connection).publish(NAMESPACE, new PayloadItem<>(activity));
    }

    /** Subscribes to contacts' activities; the listener receives {@link #EMPTY} on clear. */
    public static boolean addListener(XMPPConnection connection, PepEventListener<STalksActivity> listener) {
        return PepManager.getInstanceFor(connection).addPepEventListener(NAMESPACE, STalksActivity.class, listener);
    }
}
