/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.smack.packet.Message;
import org.jivesoftware.spark.SparkManager;
import org.jivesoftware.spark.ui.ChatRoom;
import org.jivesoftware.spark.ui.ContactItem;
import org.jivesoftware.spark.ui.rooms.ChatRoomImpl;
import org.jivesoftware.spark.ui.rooms.GroupChatRoom;
import org.jivesoftware.spark.util.SwingWorker;
import org.jivesoftware.spark.util.log.Log;
import org.jivesoftware.sparkimpl.plugin.transcripts.ChatTranscript;
import org.jivesoftware.sparkimpl.plugin.transcripts.ChatTranscripts;
import org.jivesoftware.sparkimpl.plugin.transcripts.HistoryMessage;
import org.jivesoftware.smackx.jiveproperties.packet.JivePropertiesExtension;
import org.jxmpp.jid.BareJid;
import org.jxmpp.jid.Jid;
import org.jxmpp.jid.parts.Resourcepart;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Date;
import java.util.List;

import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ACCENT;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.DIVIDER;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.FONT;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.INPUT_BG;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.MAIN_BG;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT_DIM;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT_MUTED;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.avatarColor;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.initials;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.label;

/**
 * Discord-style chat view embedded in the STalks workspace. Renders a conversation as flat
 * message rows — avatar + author + relative timestamp, consecutive messages from the same
 * author grouped, day separators between days — for both 1:1 chats ({@link ChatRoomImpl})
 * and group rooms ({@link GroupChatRoom}). Message traffic still flows through Spark's
 * ChatRoom machinery, so history, plugins and the legacy window keep working.
 */
public class STalksChatPanel extends JPanel {

    private final JPanel messageList = new JPanel();
    private final JScrollPane scroll;
    private final JTextArea input = new JTextArea();
    private final JLabel headerTitle = label("", TEXT, Font.BOLD, 15);
    private final JLabel headerSubtitle = label("", TEXT_DIM, Font.PLAIN, 12);
    private final JPanel headerAvatarHolder = new JPanel(new GridBagLayout());

    private ChatRoom room;
    private boolean group;
    private String contactName = "";
    private String myName = "";
    // Rendering state for message grouping.
    private String lastAuthor;
    private Date lastDate;
    private Date lastDayShown;

    public STalksChatPanel() {
        setLayout(new BorderLayout());
        setBackground(MAIN_BG);
        add(header(), BorderLayout.NORTH);

        messageList.setOpaque(false);
        messageList.setLayout(new BoxLayout(messageList, BoxLayout.Y_AXIS));
        messageList.setBorder(new EmptyBorder(12, 16, 12, 16));
        scroll = new JScrollPane(messageList,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(MAIN_BG);
        scroll.setBackground(MAIN_BG);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);

        add(inputBar(), BorderLayout.SOUTH);
    }

    // ================= public API =================

    /** Shows the given room in this panel, loading the local history. */
    public void open(ChatRoom room, String title, String subtitle) {
        this.room = room;
        this.group = room instanceof GroupChatRoom;
        this.contactName = title;
        try {
            myName = SparkManager.getUserManager().getNickname();
        } catch (Exception e) {
            myName = "Você";
        }
        if (myName == null || myName.isBlank()) {
            myName = "Você";
        }
        headerTitle.setText(title);
        headerSubtitle.setText(subtitle == null ? "" : subtitle);
        headerAvatarHolder.removeAll();
        if (group) {
            headerAvatarHolder.add(STalksWorkspace.icon("hash", TEXT_MUTED, 20));
        } else {
            headerAvatarHolder.add(new STalksWorkspace.Avatar(initials(title), avatarColor(title), 28, null));
        }
        headerAvatarHolder.revalidate();

        messageList.removeAll();
        lastAuthor = null;
        lastDate = null;
        lastDayShown = null;
        messageList.revalidate();
        messageList.repaint();

        if (group) {
            renderSessionTranscript();
        } else {
            loadHistory();
        }
        input.setText("");
        input.requestFocusInWindow();
    }

    public ChatRoom getRoom() {
        return room;
    }

    public boolean isShowingRoom(ChatRoom other) {
        return room != null && other != null && room == other;
    }

    /** Appends an incoming message (called on the EDT by the workspace's global listener). */
    public void handleReceived(ChatRoom target, Message message) {
        if (!isShowingRoom(target) || message.getBody() == null || message.getBody().isBlank()) {
            return;
        }
        if (group) {
            Jid from = message.getFrom();
            Resourcepart nick = from != null ? from.getResourceOrNull() : null;
            String author = nick != null ? nick.toString() : "?";
            boolean own = nick != null && nick.equals(room.getNickname());
            appendMessage(author, message.getBody(), new Date(), own);
            return;
        }
        appendMessage(contactName, message.getBody(), new Date(), false);
    }

    /** Appends an outgoing 1:1 message. MUC echoes back through {@link #handleReceived}. */
    public void handleSent(ChatRoom target, Message message) {
        if (!isShowingRoom(target) || group || message.getBody() == null || message.getBody().isBlank()) {
            return;
        }
        appendMessage(myName, message.getBody(), new Date(), true);
    }

    // ================= history =================

    /** Loads the persisted 1:1 history (off the EDT) and renders it. */
    private void loadHistory() {
        ChatRoom target = room;
        // Flush messages of this session to the history file first, so reopening shows them too.
        try {
            SparkManager.getWorkspace().getTranscriptPlugin().persistChatRoom(target);
        } catch (Exception e) {
            Log.debug("STalksChatPanel: could not persist pending history: " + e);
        }
        BareJid myBare;
        try {
            myBare = SparkManager.getSessionManager().getUserBareAddress();
        } catch (Exception e) {
            myBare = null;
        }
        BareJid me = myBare;
        new SwingWorker() {
            @Override
            public Object construct() {
                try {
                    return ChatTranscripts.getCurrentChatTranscript(target.getJid());
                } catch (Exception e) {
                    Log.warning("STalksChatPanel: could not load history for " + target.getJid(), e);
                    return null;
                }
            }

            @Override
            public void finished() {
                if (!isShowingRoom(target)) {
                    return;
                }
                ChatTranscript transcript = (ChatTranscript) getValue();
                if (transcript == null) {
                    return;
                }
                for (HistoryMessage m : transcript.getMessages()) {
                    if (m.getBody() == null || m.getBody().isBlank()) {
                        continue;
                    }
                    boolean own = me != null && m.getFrom() != null && me.equals(m.getFrom().asBareJid());
                    appendMessage(own ? myName : contactName, m.getBody(),
                        m.getDate() != null ? m.getDate() : new Date(), own);
                }
            }
        }.start();
    }

    /** Renders the messages this GroupChatRoom collected during the session. */
    private void renderSessionTranscript() {
        List<Message> transcripts;
        try {
            transcripts = room.getTranscripts();
        } catch (Exception e) {
            return;
        }
        for (Message m : transcripts) {
            if (m.getBody() == null || m.getBody().isBlank() || m.getFrom() == null) {
                continue;
            }
            Resourcepart nick = m.getFrom().getResourceOrNull();
            String author = nick != null ? nick.toString() : "?";
            boolean own = nick != null && nick.equals(room.getNickname());
            appendMessage(author, m.getBody(), messageDate(m), own);
        }
    }

    private static Date messageDate(Message message) {
        JivePropertiesExtension props = message.getExtension(JivePropertiesExtension.class);
        if (props != null && props.getProperty("date") instanceof Date) {
            return (Date) props.getProperty("date");
        }
        return new Date();
    }

    // ================= rendering =================

    /** Appends one message, adding a day separator / group header as needed. */
    private void appendMessage(String author, String body, Date date, boolean own) {
        Date now = new Date();
        if (lastDayShown == null || !STalksTimes.sameDay(lastDayShown, date)) {
            messageList.add(daySeparator(STalksTimes.dayLabel(date, now)));
            lastDayShown = date;
            lastAuthor = null;
        }
        boolean grouped = author.equals(lastAuthor) && STalksTimes.groupable(lastDate, date);
        if (grouped) {
            messageList.add(continuationRow(body));
        } else {
            messageList.add(messageRow(author, body, date, now, own));
        }
        lastAuthor = author;
        lastDate = date;
        messageList.revalidate();
        messageList.repaint();
        scrollToBottom();
    }

    private JComponent daySeparator(String text) {
        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(14, 0, 6, 0));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        GridBagConstraints line = new GridBagConstraints();
        line.fill = GridBagConstraints.HORIZONTAL;
        line.weightx = 1;
        JPanel left = new JPanel();
        left.setBackground(DIVIDER);
        left.setPreferredSize(new Dimension(10, 1));
        JPanel right = new JPanel();
        right.setBackground(DIVIDER);
        right.setPreferredSize(new Dimension(10, 1));
        GridBagConstraints mid = new GridBagConstraints();
        mid.insets = new Insets(0, 10, 0, 10);
        row.add(left, line);
        row.add(label(text, TEXT_DIM, Font.BOLD, 11), mid);
        row.add(right, line);
        return row;
    }

    /** First message of a group: avatar, author name, relative timestamp and body. */
    private JComponent messageRow(String author, String body, Date date, Date now, boolean own) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(8, 0, 1, 0));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);

        STalksWorkspace.Avatar avatar = new STalksWorkspace.Avatar(initials(author), avatarColor(author), 38, null);
        JPanel avatarBox = new JPanel(new BorderLayout());
        avatarBox.setOpaque(false);
        avatarBox.add(avatar, BorderLayout.NORTH);
        row.add(avatarBox, BorderLayout.WEST);

        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        head.setOpaque(false);
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel name = label(author, own ? ACCENT : TEXT, Font.BOLD, 14);
        head.add(name);
        head.add(Box.createHorizontalStrut(8));
        head.add(label(STalksTimes.relative(date, now), TEXT_DIM, Font.PLAIN, 11));
        col.add(head);
        col.add(bodyArea(body));
        row.add(col, BorderLayout.CENTER);

        sizeToWidth(row);
        return row;
    }

    /** Follow-up message inside a group: body only, indented under the avatar column. */
    private JComponent continuationRow(String body) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(1, 54, 1, 0));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(bodyArea(body), BorderLayout.CENTER);
        sizeToWidth(row);
        return row;
    }

    private JComponent bodyArea(String body) {
        JTextArea area = new JTextArea(body);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setForeground(TEXT_MUTED.brighter());
        area.setFont(new Font(FONT, Font.PLAIN, 14));
        area.setBorder(null);
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        return area;
    }

    /** Caps the row height to its preferred height so BoxLayout doesn't stretch it. */
    private void sizeToWidth(JComponent row) {
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height + 6));
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    // ================= header / input =================

    private JComponent header() {
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setBackground(MAIN_BG);
        header.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, DIVIDER),
            new EmptyBorder(8, 16, 8, 16)));
        header.setPreferredSize(new Dimension(0, 52));

        headerAvatarHolder.setOpaque(false);
        header.add(headerAvatarHolder, BorderLayout.WEST);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        headerTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerSubtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        titles.add(Box.createVerticalGlue());
        titles.add(headerTitle);
        titles.add(headerSubtitle);
        titles.add(Box.createVerticalGlue());
        header.add(titles, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(headerButton("folder", "Enviar arquivo", this::sendFile));
        actions.add(headerButton("id", "Ver perfil", this::viewProfile));
        actions.add(headerButton("popout", "Abrir em janela separada", this::openLegacyWindow));
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private JComponent headerButton(String iconName, String tooltip, Runnable action) {
        STalksWorkspace.RoundPanel b = new STalksWorkspace.RoundPanel(MAIN_BG, 8);
        b.hoverBg = new Color(0x3A3C42);
        b.setPreferredSize(new Dimension(34, 34));
        b.setLayout(new GridBagLayout());
        b.setToolTipText(tooltip);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.add(STalksWorkspace.icon(iconName, TEXT_MUTED, 18));
        b.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseEntered(java.awt.event.MouseEvent e) { b.hovered = true; b.repaint(); }
            @Override public void mouseExited(java.awt.event.MouseEvent e) { b.hovered = false; b.repaint(); }
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                try {
                    action.run();
                } catch (Exception ex) {
                    Log.warning("STalksChatPanel action failed", ex);
                }
            }
        });
        return b;
    }

    private JComponent inputBar() {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(MAIN_BG);
        wrap.setBorder(new EmptyBorder(0, 16, 16, 16));

        STalksWorkspace.RoundPanel pill = new STalksWorkspace.RoundPanel(INPUT_BG, 10);
        pill.setLayout(new BorderLayout());
        pill.setBorder(new EmptyBorder(10, 14, 10, 14));

        input.setOpaque(false);
        input.setBorder(null);
        input.setForeground(TEXT);
        input.setCaretColor(TEXT);
        input.setFont(new Font(FONT, Font.PLAIN, 14));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setRows(1);
        input.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() != KeyEvent.VK_ENTER) {
                    return;
                }
                if (e.isShiftDown()) {
                    return; // Shift+Enter inserts the newline normally.
                }
                e.consume();
                send();
            }
        });
        JScrollPane inputScroll = new JScrollPane(input,
            JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        inputScroll.setBorder(null);
        inputScroll.setOpaque(false);
        inputScroll.getViewport().setOpaque(false);
        pill.add(inputScroll, BorderLayout.CENTER);
        pill.setPreferredSize(new Dimension(0, 44));
        wrap.add(pill, BorderLayout.CENTER);
        return wrap;
    }

    private void send() {
        if (room == null) {
            return;
        }
        String text = input.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        input.setText("");
        try {
            room.sendMessage(text);
        } catch (Exception e) {
            Log.warning("STalksChatPanel: could not send message", e);
        }
        input.requestFocusInWindow();
    }

    // ================= header actions =================

    private void sendFile() {
        if (room == null || group) {
            return;
        }
        try {
            ContactItem item = SparkManager.getWorkspace().getContactList()
                .getContactItemByJID(room.getJid().asBareJid());
            if (item != null) {
                SparkManager.getTransferManager().sendFileTo(item);
            }
        } catch (Exception e) {
            Log.warning("STalksChatPanel: could not start file transfer", e);
        }
    }

    private void viewProfile() {
        if (room == null || group) {
            return;
        }
        try {
            SparkManager.getVCardManager().viewProfile(room.getJid().asBareJid(), this);
        } catch (Exception e) {
            Log.warning("STalksChatPanel: could not open profile", e);
        }
    }

    private void openLegacyWindow() {
        if (room == null) {
            return;
        }
        try {
            SparkManager.getChatManager().getChatContainer().activateChatRoom(room);
        } catch (Exception e) {
            Log.warning("STalksChatPanel: could not open legacy chat window", e);
        }
    }
}
