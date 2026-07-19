/**
 * Copyright (C) 2026 STalks. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.resource.Default;
import org.jivesoftware.spark.PresenceManager;
import org.jivesoftware.spark.SparkManager;
import org.jivesoftware.spark.ui.ContactItem;
import org.jivesoftware.spark.ui.conferences.ConferenceRoomBrowser;
import org.jivesoftware.spark.ui.conferences.ConferenceServices;
import org.jivesoftware.spark.ui.status.StatusBar;
import org.jivesoftware.spark.ui.status.StatusItem;
import org.jivesoftware.spark.util.SwingWorker;
import org.jivesoftware.spark.util.log.Log;
import org.jivesoftware.sparkimpl.profile.VCardEditor;
import org.jivesoftware.smack.packet.Presence;
import org.jivesoftware.smack.roster.Roster;
import org.jivesoftware.smack.roster.RosterEntry;
import org.jivesoftware.smack.roster.RosterListener;
import org.jivesoftware.smackx.usertune.UserTuneManager;
import org.jivesoftware.smackx.usertune.element.UserTuneElement;
import org.jivesoftware.smackx.vcardtemp.packet.VCard;
import org.jxmpp.jid.BareJid;
import org.jxmpp.jid.Jid;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * A modern, Discord-style main workspace for Spark, using the STalks palette on a dark base.
 * It reads the real XMPP roster (contacts, presence, display names) and opens chats on click.
 * Rendered into the existing Workspace card layout as an alternative to the classic contact list.
 */
public class STalksWorkspace extends JPanel {

    // ---- Palette: Discord-dark structure + STalks accents ----
    static final Color RAIL_BG      = new Color(0x1B1C1F);
    static final Color SIDEBAR_BG   = new Color(0x26272B);
    static final Color MAIN_BG      = new Color(0x2F3035);
    static final Color RIGHT_BG     = new Color(0x26272B);
    static final Color INPUT_BG     = new Color(0x1E1F22);
    static final Color SELECTED_BG  = new Color(0x3A3D44);
    static final Color CARD_BG      = new Color(0x303136);
    static final Color DIVIDER      = new Color(0x232428);

    static final Color ACCENT       = new Color(0x009BDB); // STalks cyan
    static final Color ACCENT_DARK  = new Color(0x014694); // STalks navy

    static final Color TEXT         = new Color(0xF2F3F5);
    static final Color TEXT_MUTED   = new Color(0xB5BAC1);
    static final Color TEXT_DIM     = new Color(0x8A9099);

    static final Color ON_AVAILABLE = new Color(0x23A55A);
    static final Color ON_AWAY      = new Color(0xF0B232);
    static final Color ON_DND       = new Color(0xF23F43);
    static final Color OFFLINE      = new Color(0x80848E);
    static final Color SPOTIFY_GREEN = new Color(0x1DB954);
    static final Color PROFILE_BG      = new Color(0x232428);
    static final Color PROFILE_CARD    = new Color(0x111214);
    static final Color PROFILE_HOVER   = new Color(0x35373C);
    static final Color PROFILE_DIVIDER = new Color(0x2E3035);

    static final String FONT = "Segoe UI";
    static final Color[] AVATAR_COLORS = {
        new Color(0x7A4FD0), new Color(0x2F7D6B), new Color(0xB0603A), new Color(0x3A6EA5),
        new Color(0x9C3B57), new Color(0x556070), new Color(0x8A6D3B), new Color(0x4F7A50)
    };

    private final JPanel contactListPanel = new JPanel();
    private final JLabel sectionLabel = label("CARREGANDO…", TEXT_DIM, Font.BOLD, 12);
    private final List<ContactVM> allContacts = new ArrayList<>();
    private String filterText = "";
    private RosterListener rosterListener;
    private Timer reloadTimer;
    private JLabel myStatusLabel;
    private Avatar myAvatar;
    private JLabel myTuneLabel;
    private volatile String myTuneText;
    private volatile String myTuneTitle;
    private volatile String myTuneArtist;
    private UserTuneManager userTuneManager;
    private final Map<BareJid, String> contactTunes = new ConcurrentHashMap<>();
    private static SpotifyNowPlaying spotifyPoller;

    public STalksWorkspace() {
        setLayout(new BorderLayout());
        setBackground(MAIN_BG);
        add(rail(), BorderLayout.WEST);

        JPanel body = new JPanel(new BorderLayout());
        body.add(sidebar(), BorderLayout.WEST);
        body.add(main(), BorderLayout.CENTER);
        body.add(rightPanel(), BorderLayout.EAST);
        add(body, BorderLayout.CENTER);

        installListeners();
        reload();
        setupUserTune();
        setupSpotify();
    }

    // ================= live roster wiring =================
    private void installListeners() {
        try {
            final Roster roster = SparkManager.getRoster();
            rosterListener = new RosterListener() {
                @Override public void entriesAdded(Collection<Jid> addresses) { scheduleReload(); }
                @Override public void entriesUpdated(Collection<Jid> addresses) { scheduleReload(); }
                @Override public void entriesDeleted(Collection<Jid> addresses) { scheduleReload(); }
                @Override public void presenceChanged(Presence presence) { scheduleReload(); }
            };
            roster.addRosterListener(rosterListener);
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not register roster listener", e);
        }
        reloadTimer = new Timer(300, e -> reload());
        reloadTimer.setRepeats(false);
    }

    /** Coalesces bursts of roster/presence events into a single reload. */
    private void scheduleReload() {
        SwingUtilities.invokeLater(() -> reloadTimer.restart());
    }

    /** Reads the roster off the EDT, then rebuilds the contact rows on the EDT. */
    private void reload() {
        new SwingWorker() {
            @Override
            public Object construct() {
                final List<ContactVM> out = new ArrayList<>();
                try {
                    final Roster roster = SparkManager.getRoster();
                    for (RosterEntry entry : roster.getEntries()) {
                        final BareJid jid = entry.getJid();
                        Presence presence;
                        try {
                            presence = PresenceManager.getPresence(jid);
                        } catch (Exception ex) {
                            presence = null;
                        }
                        String name;
                        try {
                            name = SparkManager.getUserManager().getUserNicknameFromJID(jid);
                        } catch (Exception ex) {
                            name = null;
                        }
                        if (name == null || name.isBlank()) {
                            name = entry.getName();
                        }
                        if (name == null || name.isBlank()) {
                            name = jid.toString();
                        }
                        out.add(new ContactVM(jid, name, presence));
                    }
                } catch (Exception ex) {
                    Log.warning("STalksWorkspace: failed to read roster", ex);
                }
                out.sort(Comparator
                    .comparing((ContactVM c) -> !c.online)
                    .thenComparing(c -> c.name.toLowerCase()));
                return out;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void finished() {
                allContacts.clear();
                allContacts.addAll((List<ContactVM>) getValue());
                applyFilter();
            }
        }.start();
    }

    /** Filters the loaded contacts by the search text and rebuilds the visible rows. */
    private void applyFilter() {
        final String q = filterText.trim().toLowerCase();
        final List<ContactVM> shown = new ArrayList<>();
        for (ContactVM c : allContacts) {
            if (q.isEmpty()
                || c.name.toLowerCase().contains(q)
                || (c.jid != null && c.jid.toString().toLowerCase().contains(q))) {
                shown.add(c);
            }
        }
        rebuildRows(shown);
    }

    private void rebuildRows(List<ContactVM> contacts) {
        contactListPanel.removeAll();
        int online = 0;
        for (ContactVM c : contacts) if (c.online) online++;
        sectionLabel.setText("CONTATOS — " + online + " ONLINE / " + contacts.size());

        for (ContactVM c : contacts) {
            contactListPanel.add(contactRow(c));
        }
        contactListPanel.add(Box.createVerticalGlue());
        contactListPanel.revalidate();
        contactListPanel.repaint();
    }

    /** View-model for a single contact row. */
    static class ContactVM {
        final BareJid jid; final String name; final boolean online;
        final Color dot; final String status;
        ContactVM(BareJid jid, String name, Presence p) {
            this.jid = jid; this.name = name;
            boolean avail = p != null && p.isAvailable();
            Presence.Mode mode = p != null ? p.getMode() : null;
            if (!avail) {
                this.online = false; this.dot = OFFLINE; this.status = "Offline";
            } else {
                if (mode == null) mode = Presence.Mode.available;
                Color d; String s;
                switch (mode) {
                    case away:      d = ON_AWAY; s = "Ausente"; break;
                    case xa:        d = ON_AWAY; s = "Ausente"; break;
                    case dnd:       d = ON_DND;  s = "Não perturbar"; break;
                    case chat:      d = ON_AVAILABLE; s = "Disponível para conversar"; break;
                    case available:
                    default:        d = ON_AVAILABLE; s = "Disponível"; break;
                }
                String custom = p.getStatus();
                this.online = true; this.dot = d;
                this.status = (custom != null && !custom.isBlank()) ? custom : s;
            }
        }
    }

    // ================= LEFT RAIL =================
    private JComponent rail() {
        JPanel p = new JPanel();
        p.setBackground(RAIL_BG);
        p.setPreferredSize(new Dimension(72, 0));
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(new EmptyBorder(12, 0, 12, 0));
        p.add(new Tile(48, 16, ACCENT, initials(Default.getString(Default.SHORT_NAME)), TEXT, new Font(FONT, Font.BOLD, 20), true));
        p.add(Box.createVerticalStrut(8));
        JPanel d = new JPanel(); d.setBackground(DIVIDER);
        d.setMaximumSize(new Dimension(32, 2)); d.setPreferredSize(new Dimension(32, 2));
        d.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(d);
        p.add(Box.createVerticalStrut(8));
        p.add(railAction("plus", ON_AVAILABLE, "Adicionar contato", this::addContact));
        p.add(Box.createVerticalStrut(8));
        p.add(railAction("compass", ACCENT, "Procurar salas", this::openConferenceBrowser));
        p.add(Box.createVerticalGlue());
        return p;
    }

    private JComponent railAction(String iconName, Color fg, String tooltip, Runnable action) {
        // Same footprint as the logo Tile above (48x48 squircle centered in the 72px rail).
        RoundPanel t = new RoundPanel(new Color(0x303136), 16);
        t.setLayout(new GridBagLayout());
        t.setMaximumSize(new Dimension(48, 48));
        t.setPreferredSize(new Dimension(48, 48));
        t.setAlignmentX(Component.CENTER_ALIGNMENT);
        t.setToolTipText(tooltip);
        t.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        t.add(icon(iconName, fg, 22));
        clickable(t, action);
        return t;
    }

    // ================= SIDEBAR =================
    private JComponent sidebar() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(SIDEBAR_BG);
        p.setPreferredSize(new Dimension(250, 0));

        JPanel top = new JPanel();
        top.setBackground(SIDEBAR_BG);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(new EmptyBorder(12, 10, 4, 10));
        RoundPanel pill = searchPill("Encontrar ou iniciar conversa");
        clickable(pill, this::addContact);
        top.add(pill);
        top.add(Box.createVerticalStrut(12));
        top.add(navRow("people", "Contatos", true, null));
        p.add(top, BorderLayout.NORTH);
        p.add(userPanel(), BorderLayout.SOUTH);
        return p;
    }

    private RoundPanel searchPill(String text) {
        RoundPanel r = new RoundPanel(INPUT_BG, 8);
        r.hoverBg = new Color(0x2A2B30);
        r.setLayout(new BorderLayout());
        r.setBorder(new EmptyBorder(7, 10, 7, 10));
        r.setMaximumSize(new Dimension(9999, 34));
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        r.add(label(text, TEXT_DIM, Font.PLAIN, 13), BorderLayout.CENTER);
        return r;
    }

    private JComponent navRow(String iconName, String text, boolean active, Runnable action) {
        RoundPanel r = new RoundPanel(active ? SELECTED_BG : SIDEBAR_BG, 6);
        if (!active) r.hoverBg = new Color(0x2E2F34);
        r.setLayout(new BorderLayout(10, 0));
        r.setBorder(new EmptyBorder(8, 10, 8, 10));
        r.setMaximumSize(new Dimension(9999, 38));
        r.add(icon(iconName, active ? TEXT : TEXT_MUTED, 20), BorderLayout.WEST);
        r.add(label(text, active ? TEXT : TEXT_MUTED, active ? Font.BOLD : Font.PLAIN, 14), BorderLayout.CENTER);
        if (action != null) {
            r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            clickable(r, action);
        }
        return r;
    }

    /** Adds hover feedback + a click handler that runs {@code action} on the EDT. */
    private void clickable(RoundPanel p, Runnable action) {
        p.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { p.hovered = true; p.repaint(); }
            @Override public void mouseExited(MouseEvent e) { p.hovered = false; p.repaint(); }
            @Override public void mouseClicked(MouseEvent e) {
                if (action != null) try { action.run(); } catch (Exception ex) { Log.warning("STalksWorkspace action failed", ex); }
            }
        });
    }

    private JComponent userPanel() {
        String me;
        try { me = SparkManager.getUserManager().getNickname(); } catch (Exception e) { me = null; }
        if (me == null || me.isBlank()) {
            try { me = SparkManager.getSessionManager().getUserBareAddress().toString(); } catch (Exception e) { me = "Você"; }
        }
        Presence myPresence;
        try { myPresence = SparkManager.getWorkspace().getStatusBar().getPresence(); } catch (Exception e) { myPresence = null; }
        ContactVM meVm = new ContactVM(null, me, myPresence);

        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.setBackground(new Color(0x1F2023));
        p.setBorder(new EmptyBorder(8, 8, 8, 8));
        p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Avatar av = new Avatar(initials(me), avatarColor(me), 34, meVm.dot);
        myAvatar = av;
        p.add(av, BorderLayout.WEST);
        JPanel txt = new JPanel(); txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        JLabel nm = label(me, TEXT, Font.BOLD, 13); nm.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel st = label(meVm.status, meVm.dot, Font.PLAIN, 11); st.setAlignmentX(Component.LEFT_ALIGNMENT);
        myStatusLabel = st;
        myTuneLabel = label(myTuneText == null ? "" : myTuneText, SPOTIFY_GREEN, Font.PLAIN, 11);
        myTuneLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        myTuneLabel.setVisible(myTuneText != null && !myTuneText.isBlank());
        txt.add(Box.createVerticalGlue()); txt.add(nm); txt.add(st); txt.add(myTuneLabel); txt.add(Box.createVerticalGlue());
        p.add(txt, BorderLayout.CENTER);
        JComponent gear = icon("gear", TEXT_MUTED, 18);
        p.add(gear, BorderLayout.EAST);

        MouseAdapter openProfile = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { showMiniProfile(p); }
        };
        p.addMouseListener(openProfile);
        // Clicking the avatar opens the same Discord-style mini profile.
        av.addMouseListener(openProfile);
        return p;
    }

    /** Popup with presence options + profile / preferences / sign out, mirroring Spark's status bar & menus. */
    private JPopupMenu userMenu() {
        JPopupMenu menu = styledMenu();
        try {
            StatusBar statusBar = SparkManager.getWorkspace().getStatusBar();
            for (StatusItem si : statusBar.getStatusList()) {
                menu.add(menuItem(si.getText(), si.getIcon(), () -> changeStatus(si)));
            }
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not read status list", e);
        }
        menu.addSeparator();
        menu.add(menuItem("Editar perfil…", null, this::editOwnProfile));
        menu.add(menuItem("Configurações…", null, this::openPreferences));
        menu.addSeparator();
        menu.add(menuItem("Sair", null, () -> SparkManager.getMainWindow().logout(false)));
        return menu;
    }

    // ================= Discord-style mini profile =================
    /** Opens the Discord-style mini profile popout anchored above the user panel. */
    private void showMiniProfile(Component anchor) {
        JPopupMenu popup = new JPopupMenu();
        popup.setBorder(new EmptyBorder(0, 0, 0, 0));
        popup.setBackground(PROFILE_BG);
        renderMiniProfile(popup, anchor, false, null);
    }

    /**
     * (Re)builds the mini profile into {@code popup} and (re)shows it above {@code anchor}. The status
     * list expands inline — there is no separate status popup — and selecting a status applies it and
     * re-renders in place, so the mini profile stays open when you change status.
     *
     * @param statusExpanded   whether the inline status list is showing.
     * @param presenceOverride presence to render immediately (e.g. a just-selected status), or null to read the current one.
     */
    private void renderMiniProfile(JPopupMenu popup, Component anchor, boolean statusExpanded, Presence presenceOverride) {
        String name;
        try { name = SparkManager.getUserManager().getNickname(); } catch (Exception e) { name = null; }
        BareJid bareJid = null;
        try { bareJid = SparkManager.getSessionManager().getUserBareAddress(); } catch (Exception ignored) { }
        if (name == null || name.isBlank()) {
            name = bareJid != null ? bareJid.toString() : "Você";
        }
        final String localpart = (bareJid != null && bareJid.getLocalpartOrNull() != null)
            ? bareJid.getLocalpartOrNull().toString() : name;
        final String fullJid = bareJid != null ? bareJid.toString() : name;
        Presence presence = presenceOverride;
        if (presence == null) {
            try { presence = SparkManager.getWorkspace().getStatusBar().getPresence(); } catch (Exception e) { presence = null; }
        }
        final ContactVM me = new ContactVM(null, name, presence);
        final String customStatus = presence != null ? presence.getStatus() : null;

        final int w = 300;
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(PROFILE_BG);
        card.setBorder(new EmptyBorder(0, 0, 10, 0));

        card.add(miniHeader(name, me, customStatus, w));

        // Name + username
        JPanel idBlock = new JPanel();
        idBlock.setOpaque(false);
        idBlock.setLayout(new BoxLayout(idBlock, BoxLayout.Y_AXIS));
        idBlock.setBorder(new EmptyBorder(4, 16, 8, 16));
        idBlock.setAlignmentX(Component.LEFT_ALIGNMENT);
        idBlock.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        JLabel nameLabel = label(name, TEXT, Font.BOLD, 20); nameLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel userLabel = label(localpart, TEXT_MUTED, Font.PLAIN, 13); userLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        idBlock.add(nameLabel);
        idBlock.add(Box.createVerticalStrut(1));
        idBlock.add(userLabel);
        card.add(idBlock);

        // Activity: the Spotify track we are currently publishing (if any).
        if (myTuneTitle != null && !myTuneTitle.isBlank()) {
            card.add(miniActivity(myTuneTitle, myTuneArtist));
        }

        // Menu
        JPanel menu = new JPanel();
        menu.setOpaque(false);
        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        menu.setBorder(new EmptyBorder(6, 8, 0, 8));
        menu.setAlignmentX(Component.LEFT_ALIGNMENT);
        menu.add(miniRow("pencil", "Editar perfil", null, () -> { popup.setVisible(false); editOwnProfile(); }));
        menu.add(miniStatusRow(me, () -> renderMiniProfile(popup, anchor, !statusExpanded, null)));
        menu.add(miniDivider());
        menu.add(miniRow("switch", "Mudar de conta", "chevron", () -> { popup.setVisible(false); SparkManager.getMainWindow().logout(false); }));
        menu.add(miniRow("id", "Copiar ID do usuário", null, () -> { popup.setVisible(false); copyToClipboard(fullJid); }));
        card.add(menu);

        // Root: profile on the left; toggling the status row opens the status chooser to the side.
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(PROFILE_BG);
        root.add(card, BorderLayout.WEST);
        if (statusExpanded) {
            root.add(miniStatusColumn(popup, anchor), BorderLayout.EAST);
        }

        // Rebuild in place so the profile stays open across re-renders; it grows sideways, not away.
        popup.removeAll();
        popup.add(root);
        popup.pack();
        int h = root.getPreferredSize().height;
        popup.show(anchor, 8, -h - 8);
    }

    /** Banner + overlapping avatar (+ optional custom-status bubble), painted like Discord's popout header. */
    private JComponent miniHeader(String name, ContactVM me, String customStatus, int w) {
        final int bh = 56, av = 72, ax = 14, ay = bh - 30;
        JComponent header = new JComponent() {
            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, ACCENT, w, bh, ACCENT_DARK));
                g.fillRect(0, 0, w, bh);
                // Background ring "cutout" behind the avatar.
                g.setColor(PROFILE_BG);
                g.fill(new Ellipse2D.Float(ax - 2, ay - 2, av + 8, av + 8));
                g.dispose();
            }
        };
        header.setLayout(null);
        Dimension size = new Dimension(w, ay + av + 12);
        header.setPreferredSize(size);
        header.setMinimumSize(size);
        header.setMaximumSize(size);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);

        Avatar avatar = new Avatar(initials(name), avatarColor(name), av, me.dot);
        avatar.setBounds(ax, ay, av + 4, av + 4);
        header.add(avatar);

        if (customStatus != null && !customStatus.isBlank() && !customStatus.equalsIgnoreCase(me.status)) {
            int bx = ax + av + 12;
            JComponent bubble = miniBubble(customStatus);
            Dimension bp = bubble.getPreferredSize();
            int bw = Math.min(bp.width, w - bx - 14);
            bubble.setBounds(bx, ay + 4, bw, bp.height);
            header.add(bubble);
        }
        return header;
    }

    private JComponent miniBubble(String text) {
        RoundPanel b = new RoundPanel(PROFILE_CARD, 10);
        b.setLayout(new BorderLayout());
        b.setBorder(new EmptyBorder(6, 10, 6, 10));
        b.add(label(ellipsize(text, 30), TEXT_MUTED, Font.PLAIN, 12), BorderLayout.CENTER);
        return b;
    }

    /** "Ouvindo Spotify" rich-presence card (mirrors Discord's activity block). */
    private JComponent miniActivity(String title, String artist) {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(2, 12, 4, 12));
        wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 108));

        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JLabel section = label("OUVINDO SPOTIFY", TEXT_MUTED, Font.BOLD, 11);
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(section);
        col.add(Box.createVerticalStrut(6));

        RoundPanel c = new RoundPanel(PROFILE_CARD, 8);
        c.setLayout(new BorderLayout(10, 0));
        c.setBorder(new EmptyBorder(10, 10, 10, 10));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
        RoundPanel tile = new RoundPanel(SPOTIFY_GREEN, 8);
        tile.setPreferredSize(new Dimension(46, 46));
        tile.setLayout(new GridBagLayout());
        tile.add(label("♪", Color.WHITE, Font.BOLD, 22));
        c.add(tile, BorderLayout.WEST);
        JPanel t = new JPanel();
        t.setOpaque(false);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        JLabel titleLabel = label(ellipsize(title, 32), TEXT, Font.BOLD, 14); titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel artistLabel = label((artist == null || artist.isBlank()) ? "Spotify" : "por " + ellipsize(artist, 32), TEXT_MUTED, Font.PLAIN, 12);
        artistLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        t.add(Box.createVerticalGlue());
        t.add(titleLabel);
        t.add(artistLabel);
        t.add(Box.createVerticalGlue());
        c.add(t, BorderLayout.CENTER);
        col.add(c);
        wrap.add(col, BorderLayout.CENTER);
        return wrap;
    }

    private JComponent miniRow(String iconName, String text, String trailingIcon, Runnable action) {
        RoundPanel r = new RoundPanel(PROFILE_BG, 6);
        r.hoverBg = PROFILE_HOVER;
        r.setLayout(new BorderLayout(12, 0));
        r.setBorder(new EmptyBorder(9, 12, 9, 12));
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        r.add(icon(iconName, TEXT_MUTED, 18), BorderLayout.WEST);
        r.add(label(text, TEXT, Font.PLAIN, 14), BorderLayout.CENTER);
        if (trailingIcon != null) {
            r.add(icon(trailingIcon, TEXT_DIM, 16), BorderLayout.EAST);
        }
        clickable(r, action);
        return r;
    }

    /** The presence row: shows the current status and toggles the inline status list on click. */
    private JComponent miniStatusRow(ContactVM me, Runnable onToggle) {
        RoundPanel r = new RoundPanel(PROFILE_BG, 6);
        r.hoverBg = PROFILE_HOVER;
        r.setLayout(new BorderLayout(12, 0));
        r.setBorder(new EmptyBorder(9, 12, 9, 12));
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        r.add(label("●", me.dot, Font.PLAIN, 13), BorderLayout.WEST);
        r.add(label(me.status, TEXT, Font.PLAIN, 14), BorderLayout.CENTER);
        r.add(icon("chevron", TEXT_DIM, 16), BorderLayout.EAST);
        clickable(r, onToggle);
        return r;
    }

    /** A single selectable status inside the expanded inline status list. */
    private JComponent miniStatusOption(StatusItem si, Runnable onSelect) {
        Color dot = new ContactVM(null, "", si.getPresence()).dot;
        RoundPanel r = new RoundPanel(PROFILE_BG, 6);
        r.hoverBg = PROFILE_HOVER;
        r.setLayout(new BorderLayout(12, 0));
        r.setBorder(new EmptyBorder(7, 20, 7, 12));
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        r.add(label("●", dot, Font.PLAIN, 12), BorderLayout.WEST);
        r.add(label(si.getText(), TEXT_MUTED, Font.PLAIN, 13), BorderLayout.CENTER);
        clickable(r, onSelect);
        return r;
    }

    /** The status chooser column that opens to the side of the profile (same popup, so it never closes it). */
    private JComponent miniStatusColumn(JPopupMenu popup, Component anchor) {
        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        col.setBackground(PROFILE_BG);
        col.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 1, 0, 0, PROFILE_DIVIDER),
            new EmptyBorder(12, 12, 12, 12)));
        JLabel title = label("DEFINIR STATUS", TEXT_MUTED, Font.BOLD, 11);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(title);
        col.add(Box.createVerticalStrut(8));
        try {
            for (StatusItem si : SparkManager.getWorkspace().getStatusBar().getStatusList()) {
                JComponent option = miniStatusOption(si, () -> {
                    changeStatus(si);
                    renderMiniProfile(popup, anchor, false, si.getPresence());
                });
                option.setAlignmentX(Component.LEFT_ALIGNMENT);
                col.add(option);
                col.add(Box.createVerticalStrut(2));
            }
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not read status list", e);
        }
        Dimension fixed = new Dimension(210, col.getPreferredSize().height);
        col.setPreferredSize(fixed);
        col.setMinimumSize(fixed);
        return col;
    }

    private JComponent miniDivider() {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(6, 4, 6, 4));
        wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 13));
        wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel line = new JPanel();
        line.setBackground(PROFILE_DIVIDER);
        line.setPreferredSize(new Dimension(10, 1));
        wrap.add(line, BorderLayout.CENTER);
        return wrap;
    }

    private void copyToClipboard(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not copy to clipboard", e);
        }
    }

    private static String ellipsize(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, Math.max(1, max - 1)).trim() + "…";
    }

    // ================= MAIN =================
    private JComponent main() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(MAIN_BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(MAIN_BG);
        header.setBorder(new EmptyBorder(0, 16, 0, 16));
        header.setPreferredSize(new Dimension(0, 48));
        // GridBag centers the title and the action button vertically in the 48px header.
        JPanel left = new JPanel(new GridBagLayout());
        left.setOpaque(false);
        left.add(icon("people", TEXT_MUTED, 20), new GridBagConstraints());
        GridBagConstraints titleC = new GridBagConstraints();
        titleC.insets = new Insets(0, 10, 0, 0);
        left.add(label("Contatos", TEXT, Font.BOLD, 15), titleC);
        header.add(left, BorderLayout.WEST);
        JPanel right = new JPanel(new GridBagLayout());
        right.setOpaque(false);
        RoundPanel addBtn = new RoundPanel(ACCENT, 6);
        addBtn.hoverBg = ACCENT_DARK;
        addBtn.setBorder(new EmptyBorder(6, 14, 6, 14));
        addBtn.setLayout(new GridBagLayout());
        addBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addBtn.add(label("Adicionar contato", Color.WHITE, Font.BOLD, 13));
        clickable(addBtn, this::addContact);
        right.add(addBtn, new GridBagConstraints());
        header.add(right, BorderLayout.EAST);
        p.add(header, BorderLayout.NORTH);

        JPanel bodyWrap = new JPanel(new BorderLayout());
        bodyWrap.setBackground(MAIN_BG);
        JPanel topDivider = new JPanel(); topDivider.setBackground(DIVIDER);
        topDivider.setPreferredSize(new Dimension(0, 1));
        bodyWrap.add(topDivider, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(MAIN_BG);
        body.setBorder(new EmptyBorder(16, 24, 8, 24));

        JPanel headerRow = new JPanel();
        headerRow.setOpaque(false);
        headerRow.setLayout(new BoxLayout(headerRow, BoxLayout.Y_AXIS));
        RoundPanel search = new RoundPanel(INPUT_BG, 8);
        search.setLayout(new BorderLayout(8, 0));
        search.setBorder(new EmptyBorder(9, 12, 9, 12));
        search.setMaximumSize(new Dimension(9999, 40));
        search.setAlignmentX(Component.LEFT_ALIGNMENT);
        search.add(icon("search", TEXT_DIM, 16), BorderLayout.WEST);
        JTextField searchField = new JTextField();
        searchField.setOpaque(false);
        searchField.setBorder(null);
        searchField.setForeground(TEXT);
        searchField.setCaretColor(TEXT);
        searchField.setFont(new Font(FONT, Font.PLAIN, 13));
        searchField.putClientProperty("JTextField.placeholderText", "Buscar contatos");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            void update() { filterText = searchField.getText(); applyFilter(); }
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { update(); }
        });
        search.add(searchField, BorderLayout.CENTER);
        headerRow.add(search);
        headerRow.add(Box.createVerticalStrut(14));
        sectionLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel secRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        secRow.setOpaque(false); secRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        secRow.setMaximumSize(new Dimension(9999, 20));
        secRow.add(sectionLabel);
        headerRow.add(secRow);
        body.add(headerRow, BorderLayout.NORTH);

        contactListPanel.setOpaque(false);
        contactListPanel.setLayout(new BoxLayout(contactListPanel, BoxLayout.Y_AXIS));
        contactListPanel.setBorder(new EmptyBorder(8, 0, 0, 0));
        JScrollPane scroll = new JScrollPane(contactListPanel,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(MAIN_BG);
        scroll.setBackground(MAIN_BG);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        body.add(scroll, BorderLayout.CENTER);

        bodyWrap.add(body, BorderLayout.CENTER);
        p.add(bodyWrap, BorderLayout.CENTER);
        return p;
    }

    private JComponent contactRow(ContactVM c) {
        final RoundPanel r = new RoundPanel(MAIN_BG, 8);
        r.hoverBg = new Color(0x35363C);
        r.setLayout(new BorderLayout(12, 0));
        r.setBorder(new EmptyBorder(8, 8, 8, 8));
        r.setMaximumSize(new Dimension(9999, 60));
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        Avatar av = new Avatar(initials(c.name), avatarColor(c.name), 40, c.dot);
        if (!c.online) av.dim = true;
        r.add(av, BorderLayout.WEST);

        JPanel txt = new JPanel(); txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        JLabel nm = label(c.name, c.online ? TEXT : TEXT_DIM, Font.BOLD, 15);
        nm.setAlignmentX(Component.LEFT_ALIGNMENT);
        // A contact's current Spotify track (published via XEP-0118 User Tune) replaces the status line.
        String tune = c.jid != null ? contactTunes.get(c.jid) : null;
        JLabel st = tune != null
            ? label(tune, SPOTIFY_GREEN, Font.PLAIN, 12)
            : label(c.status, TEXT_DIM, Font.PLAIN, 12);
        st.setAlignmentX(Component.LEFT_ALIGNMENT);
        txt.add(Box.createVerticalGlue()); txt.add(nm); txt.add(st); txt.add(Box.createVerticalGlue());
        r.add(txt, BorderLayout.CENTER);

        // GridBag keeps the two circle buttons vertically centered whatever the row height.
        JPanel actions = new JPanel(new GridBagLayout());
        actions.setOpaque(false);
        actions.add(circleButton("chat", "Iniciar conversa", () -> openChat(c)), new GridBagConstraints());
        GridBagConstraints moreC = new GridBagConstraints();
        moreC.insets = new Insets(0, 6, 0, 0);
        actions.add(circleButton("dots", "Mais ações", () -> contactMenu(c).show(r, r.getWidth() - 40, r.getHeight())), moreC);
        r.add(actions, BorderLayout.EAST);

        if (c.jid != null) {
            r.addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { r.hovered = true; r.repaint(); }
                @Override public void mouseExited(MouseEvent e) { r.hovered = false; r.repaint(); }
                @Override public void mousePressed(MouseEvent e) { maybePopup(e); }
                @Override public void mouseReleased(MouseEvent e) { maybePopup(e); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger()) openChat(c);
                }
                private void maybePopup(MouseEvent e) {
                    if (e.isPopupTrigger()) contactMenu(c).show(r, e.getX(), e.getY());
                }
            });
        }
        return r;
    }

    private void openChat(ContactVM c) {
        try {
            SparkManager.getChatManager().activateChat(c.jid, c.name);
        } catch (Exception ex) {
            Log.warning("STalksWorkspace: could not open chat with " + c.jid, ex);
        }
    }

    /** Context menu for a contact, wired to Spark's existing actions. */
    private JPopupMenu contactMenu(ContactVM c) {
        JPopupMenu menu = styledMenu();
        menu.add(menuItem("Iniciar conversa", null, () -> openChat(c)));
        menu.add(menuItem("Enviar arquivo…", null, () -> sendFile(c)));
        menu.add(menuItem("Ver perfil…", null,
            () -> SparkManager.getVCardManager().viewProfile(c.jid, STalksWorkspace.this)));
        menu.addSeparator();
        menu.add(menuItem("Renomear…", null, () -> renameContact(c)));
        menu.add(menuItem("Remover contato", null, () -> removeContact(c)));
        return menu;
    }

    private JComponent circleButton(String iconName, String tooltip, Runnable action) {
        RoundPanel b = new RoundPanel(new Color(0x3A3C42), 999);
        b.hoverBg = new Color(0x4A4D55);
        b.setPreferredSize(new Dimension(36, 36));
        b.setLayout(new GridBagLayout());
        b.setToolTipText(tooltip);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.add(icon(iconName, TEXT_MUTED, 17));
        clickable(b, action);
        return b;
    }

    // ================= RIGHT =================
    private JComponent rightPanel() {
        JPanel p = new JPanel();
        p.setBackground(RIGHT_BG);
        p.setPreferredSize(new Dimension(240, 0));
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(new EmptyBorder(16, 14, 16, 14));
        JLabel h = label("Ativo agora", TEXT, Font.BOLD, 18);
        h.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(h);
        p.add(Box.createVerticalStrut(12));
        JLabel hint = label("<html>Quando seus contatos<br>iniciarem conversas ou<br>entrarem em salas, aparecem aqui.</html>", TEXT_DIM, Font.PLAIN, 12);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(hint);
        return p;
    }

    // ================= actions (wired to existing Spark features) =================
    private void addContact() {
        STalksAddContactDialog.show(SparkManager.getMainWindow());
    }

    private void openConferenceBrowser() {
        try {
            new ConferenceRoomBrowser(ConferenceServices.getBookmarkedConferences(),
                ConferenceServices.getDefaultServiceName()).invoke();
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not open conference browser", e);
        }
    }

    private void openPreferences() {
        SparkManager.getPreferenceManager().showPreferences();
    }

    private void editOwnProfile() {
        new SwingWorker() {
            @Override public Object construct() {
                try { return SparkManager.getVCardManager().getVCard(); }
                catch (Exception e) { Log.warning("STalksWorkspace: could not load own vCard", e); return null; }
            }
            @Override public void finished() {
                try { new VCardEditor().editProfile((VCard) getValue(), STalksWorkspace.this); }
                catch (Exception e) { Log.warning("STalksWorkspace: could not edit profile", e); }
            }
        }.start();
    }

    private void changeStatus(StatusItem si) {
        try { SparkManager.getSessionManager().changePresence(si.getPresence()); }
        catch (Exception e) { Log.warning("STalksWorkspace: could not change presence", e); }
        refreshOwnPresence();
        scheduleReload();
    }

    private void refreshOwnPresence() {
        Presence p;
        try { p = SparkManager.getWorkspace().getStatusBar().getPresence(); } catch (Exception e) { p = null; }
        ContactVM me = new ContactVM(null, "", p);
        if (myStatusLabel != null) { myStatusLabel.setText(me.status); myStatusLabel.setForeground(me.dot); }
        if (myAvatar != null) { myAvatar.presence = me.dot; myAvatar.repaint(); }
    }

    // ================= Spotify "now playing" (XEP-0118 User Tune) =================
    /** Starts polling the local Spotify app and publishing the current track as XMPP User Tune. */
    private void setupSpotify() {
        // Only one poller across the app; stop the previous workspace's poller on re-login.
        if (spotifyPoller != null) {
            spotifyPoller.stop();
        }
        spotifyPoller = new SpotifyNowPlaying(this::onOwnTrack);
        spotifyPoller.start();
    }

    /** Subscribes to contacts' User Tune so their current track shows on their contact row. */
    private void setupUserTune() {
        try {
            userTuneManager = UserTuneManager.getInstanceFor(SparkManager.getConnection());
            // PepEventListener<UserTuneElement>: (from, event, id, carrierMessage).
            userTuneManager.addUserTuneListener((jid, element, id, message) -> {
                String text = tuneText(element);
                if (text == null) {
                    contactTunes.remove(jid);
                } else {
                    contactTunes.put(jid, text);
                }
                scheduleReload();
            });
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not set up User Tune", e);
        }
    }

    /** Poller callback (background thread): publishes the track, then refreshes the local panel on the EDT. */
    private void onOwnTrack(SpotifyNowPlaying.Track track) {
        publishTune(track);
        myTuneText = track == null ? null : tuneText(track.artist, track.title);
        myTuneTitle = track == null ? null : track.title;
        myTuneArtist = track == null ? null : track.artist;
        SwingUtilities.invokeLater(this::refreshOwnTune);
    }

    private void publishTune(SpotifyNowPlaying.Track track) {
        if (userTuneManager == null) {
            return;
        }
        try {
            if (track == null) {
                userTuneManager.clearUserTune();
            } else {
                userTuneManager.publishUserTune(UserTuneElement.getBuilder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setSource("Spotify")
                    .build());
            }
        } catch (Exception e) {
            Log.debug("STalksWorkspace: could not publish User Tune: " + e);
        }
    }

    private void refreshOwnTune() {
        if (myTuneLabel == null) {
            return;
        }
        boolean show = myTuneText != null && !myTuneText.isBlank();
        if (show) {
            myTuneLabel.setText(myTuneText);
        }
        myTuneLabel.setVisible(show);
        // A visibility/size change inside the BoxLayout needs a re-layout to take effect.
        myTuneLabel.revalidate();
        myTuneLabel.repaint();
    }

    private static String tuneText(UserTuneElement element) {
        if (element == null || element.getTitle() == null || element.getTitle().isBlank()) {
            return null;
        }
        return tuneText(element.getArtist(), element.getTitle());
    }

    /** Formats a track as "♪ Title · Artist" (a BMP note glyph that renders in Segoe UI, unlike an emoji). */
    private static String tuneText(String artist, String title) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) {
            return null;
        }
        return (artist == null || artist.isBlank()) ? "♪ " + t : "♪ " + t + " · " + artist.trim();
    }

    private void sendFile(ContactVM c) {
        try {
            ContactItem item = SparkManager.getWorkspace().getContactList().getContactItemByJID(c.jid);
            if (item != null) {
                SparkManager.getTransferManager().sendFileTo(item);
            } else {
                Log.warning("STalksWorkspace: no contact item to send a file to " + c.jid);
            }
        } catch (Exception e) {
            Log.warning("STalksWorkspace: could not start file transfer", e);
        }
    }

    private void renameContact(ContactVM c) {
        String input = JOptionPane.showInputDialog(this, "Novo nome para o contato:", c.name);
        if (input == null) return;
        final String newName = input.trim().isEmpty() ? null : input.trim();
        new SwingWorker() {
            @Override public Object construct() {
                try {
                    RosterEntry entry = SparkManager.getRoster().getEntry(c.jid);
                    if (entry != null) entry.setName(newName);
                } catch (Exception e) { Log.warning("STalksWorkspace: could not rename contact", e); }
                return null;
            }
            @Override public void finished() { scheduleReload(); }
        }.start();
    }

    private void removeContact(ContactVM c) {
        int r = JOptionPane.showConfirmDialog(this,
            "Remover " + c.name + " da sua lista de contatos?", "Remover contato",
            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r != JOptionPane.YES_OPTION) return;
        new SwingWorker() {
            @Override public Object construct() {
                try {
                    Roster roster = SparkManager.getRoster();
                    RosterEntry entry = roster.getEntry(c.jid);
                    if (entry != null) roster.removeEntry(entry);
                } catch (Exception e) { Log.warning("STalksWorkspace: could not remove contact", e); }
                return null;
            }
            @Override public void finished() { scheduleReload(); }
        }.start();
    }

    // ================= menu helpers (dark styled) =================
    private JPopupMenu styledMenu() {
        JPopupMenu m = new JPopupMenu();
        m.setBackground(new Color(0x2B2D31));
        m.setBorder(new EmptyBorder(6, 4, 6, 4));
        return m;
    }

    private JMenuItem menuItem(String text, javax.swing.Icon ic, Runnable action) {
        JMenuItem mi = new JMenuItem(text, ic);
        mi.setBackground(new Color(0x2B2D31));
        mi.setForeground(TEXT);
        mi.setFont(new Font(FONT, Font.PLAIN, 13));
        mi.setBorder(new EmptyBorder(6, 10, 6, 16));
        mi.addActionListener(e -> {
            try { action.run(); } catch (Exception ex) { Log.warning("STalksWorkspace menu action failed", ex); }
        });
        return mi;
    }

    // ================= shared bits =================
    static JLabel label(String text, Color fg, int style, int size) {
        JLabel l = new JLabel(text);
        l.setForeground(fg);
        l.setFont(new Font(FONT, style, size));
        return l;
    }

    static String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("[\\s@._-]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty()) { sb.append(Character.toUpperCase(p.charAt(0))); if (sb.length() == 2) break; }
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    static Color avatarColor(String seed) {
        if (seed == null) return AVATAR_COLORS[0];
        return AVATAR_COLORS[Math.floorMod(seed.hashCode(), AVATAR_COLORS.length)];
    }

    static JComponent icon(String name, Color color, int size) { return new Icon(name, color, size); }

    /** Rounded background panel, with optional hover fill. */
    static class RoundPanel extends JPanel {
        final Color bg; final int arc; Color hoverBg; boolean hovered;
        RoundPanel(Color bg, int arc) { this.bg = bg; this.arc = arc; setOpaque(false); }
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(hovered && hoverBg != null ? hoverBg : bg);
            int a = Math.min(arc, Math.min(getWidth(), getHeight()));
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), a, a));
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** Squircle tile for rail icons. */
    static class Tile extends JComponent {
        final int size, arc; final Color bg, fg; final String text; final Font font; final boolean active;
        Tile(int size, int arc, Color bg, String text, Color fg, Font font, boolean active) {
            this.size = size; this.arc = arc; this.bg = bg; this.text = text; this.fg = fg; this.font = font; this.active = active;
            setAlignmentX(Component.CENTER_ALIGNMENT);
            setMaximumSize(new Dimension(72, size)); setPreferredSize(new Dimension(72, size));
        }
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int x = (getWidth() - size) / 2, y = (getHeight() - size) / 2;
            if (active) { g.setColor(TEXT); g.fill(new RoundRectangle2D.Float(0, y + 4, 4, size - 8, 4, 4)); }
            g.setColor(bg);
            g.fill(new RoundRectangle2D.Float(x, y, size, size, arc, arc));
            g.setColor(fg); g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(text, x + (size - fm.stringWidth(text)) / 2, y + (size + fm.getAscent() - fm.getDescent()) / 2);
            g.dispose();
        }
    }

    /** Circular avatar with initials + presence dot. */
    static class Avatar extends JComponent {
        final String initials; final Color bg; Color presence; final int size; boolean dim;
        Avatar(String initials, Color bg, int size, Color presence) {
            this.initials = initials; this.bg = bg; this.size = size; this.presence = presence;
            Dimension d = new Dimension(size + 4, size + 4);
            setPreferredSize(d); setMinimumSize(d); setMaximumSize(d);
        }
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            // Center the avatar when a layout stretches this component beyond its preferred size.
            g.translate(Math.max(0, (getWidth() - size - 4) / 2), Math.max(0, (getHeight() - size - 4) / 2));
            Composite old = g.getComposite();
            if (dim) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
            g.setColor(bg);
            g.fill(new Ellipse2D.Float(0, 0, size, size));
            g.setColor(TEXT);
            g.setFont(new Font(FONT, Font.BOLD, Math.round(size * 0.38f)));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(initials, (size - fm.stringWidth(initials)) / 2f, (size + fm.getAscent() - fm.getDescent()) / 2f);
            g.setComposite(old);
            if (presence != null) {
                int d = Math.round(size * 0.34f);
                int px = size - d, py = size - d;
                g.setColor(SIDEBAR_BG);
                g.fill(new Ellipse2D.Float(px - 3, py - 3, d + 6, d + 6));
                g.setColor(presence);
                g.fill(new Ellipse2D.Float(px, py, d, d));
            }
            g.dispose();
        }
    }

    /** Minimal vector icon (avoids missing emoji glyphs). */
    static class Icon extends JComponent {
        final String name; final Color color; final int s;
        Icon(String name, Color color, int s) {
            this.name = name; this.color = color; this.s = s;
            Dimension d = new Dimension(s, s); setPreferredSize(d); setMinimumSize(d); setMaximumSize(d);
        }
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // Center the glyph when a layout stretches this component beyond its icon size.
            g.translate((getWidth() - s) / 2, (getHeight() - s) / 2);
            g.setColor(color);
            g.setStroke(new BasicStroke(Math.max(1.6f, s / 11f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float u = s / 24f;
            switch (name) {
                case "people":
                    g.draw(new Ellipse2D.Float(8*u, 4*u, 8*u, 8*u));
                    g.draw(new java.awt.geom.Arc2D.Float(4*u, 13*u, 16*u, 14*u, 20, 140, java.awt.geom.Arc2D.OPEN));
                    break;
                case "chat":
                    g.draw(new RoundRectangle2D.Float(3*u, 5*u, 18*u, 12*u, 6*u, 6*u));
                    g.fillPolygon(new int[]{(int)(8*u),(int)(13*u),(int)(8*u)}, new int[]{(int)(16*u),(int)(16*u),(int)(21*u)}, 3);
                    break;
                case "folder":
                    g.draw(new RoundRectangle2D.Float(3*u, 7*u, 18*u, 12*u, 3*u, 3*u));
                    g.draw(new java.awt.geom.Line2D.Float(3*u, 7*u, 3*u, 5*u));
                    g.draw(new java.awt.geom.Line2D.Float(3*u, 5*u, 8*u, 5*u));
                    g.draw(new java.awt.geom.Line2D.Float(8*u, 5*u, 10*u, 7*u));
                    break;
                case "gear":
                    g.draw(new Ellipse2D.Float(9*u, 9*u, 6*u, 6*u));
                    for (int i = 0; i < 8; i++) {
                        double a = Math.toRadians(i * 45); float cx = 12*u, cy = 12*u;
                        g.draw(new java.awt.geom.Line2D.Float(cx + (float)Math.cos(a)*6*u, cy + (float)Math.sin(a)*6*u,
                            cx + (float)Math.cos(a)*9*u, cy + (float)Math.sin(a)*9*u));
                    }
                    break;
                case "search":
                    g.draw(new Ellipse2D.Float(4*u, 4*u, 12*u, 12*u));
                    g.draw(new java.awt.geom.Line2D.Float(15*u, 15*u, 20*u, 20*u));
                    break;
                case "plus":
                    g.draw(new java.awt.geom.Line2D.Float(12*u, 5*u, 12*u, 19*u));
                    g.draw(new java.awt.geom.Line2D.Float(5*u, 12*u, 19*u, 12*u));
                    break;
                case "compass":
                    g.draw(new Ellipse2D.Float(4*u, 4*u, 16*u, 16*u));
                    g.fillPolygon(new int[]{(int)(12*u),(int)(16*u),(int)(12*u),(int)(8*u)},
                                  new int[]{(int)(8*u),(int)(12*u),(int)(16*u),(int)(12*u)}, 4);
                    break;
                case "dots":
                    for (int i = 0; i < 3; i++) g.fill(new Ellipse2D.Float((5+i*7)*u, 11*u, 2.4f*u, 2.4f*u));
                    break;
                case "pencil":
                    g.draw(new java.awt.geom.Line2D.Float(14*u, 4*u, 20*u, 10*u));
                    g.draw(new java.awt.geom.Line2D.Float(4*u, 14*u, 14*u, 4*u));
                    g.draw(new java.awt.geom.Line2D.Float(10*u, 20*u, 20*u, 10*u));
                    g.draw(new java.awt.geom.Line2D.Float(4*u, 14*u, 4*u, 20*u));
                    g.draw(new java.awt.geom.Line2D.Float(4*u, 20*u, 10*u, 20*u));
                    break;
                case "chevron":
                    g.draw(new java.awt.geom.Line2D.Float(9*u, 6*u, 15*u, 12*u));
                    g.draw(new java.awt.geom.Line2D.Float(15*u, 12*u, 9*u, 18*u));
                    break;
                case "id":
                    g.draw(new RoundRectangle2D.Float(3*u, 6*u, 18*u, 12*u, 3*u, 3*u));
                    g.draw(new Ellipse2D.Float(6*u, 10*u, 4*u, 4*u));
                    g.draw(new java.awt.geom.Line2D.Float(13*u, 11*u, 18*u, 11*u));
                    g.draw(new java.awt.geom.Line2D.Float(13*u, 14*u, 17*u, 14*u));
                    break;
                case "switch":
                    g.draw(new java.awt.geom.Line2D.Float(5*u, 9*u, 18*u, 9*u));
                    g.draw(new java.awt.geom.Line2D.Float(15*u, 6*u, 18*u, 9*u));
                    g.draw(new java.awt.geom.Line2D.Float(15*u, 12*u, 18*u, 9*u));
                    g.draw(new java.awt.geom.Line2D.Float(19*u, 15*u, 6*u, 15*u));
                    g.draw(new java.awt.geom.Line2D.Float(9*u, 12*u, 6*u, 15*u));
                    g.draw(new java.awt.geom.Line2D.Float(9*u, 18*u, 6*u, 15*u));
                    break;
            }
            g.dispose();
        }
    }
}
