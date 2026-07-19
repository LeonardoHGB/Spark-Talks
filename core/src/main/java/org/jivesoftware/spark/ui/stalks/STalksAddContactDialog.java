/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.spark.SparkManager;
import org.jivesoftware.spark.UserManager;
import org.jivesoftware.spark.util.SwingWorker;
import org.jivesoftware.spark.util.log.Log;
import org.jivesoftware.smack.SmackException;
import org.jivesoftware.smack.XMPPException;
import org.jivesoftware.smack.packet.StanzaError;
import org.jivesoftware.smack.roster.Roster;
import org.jivesoftware.smackx.iqlast.LastActivityManager;
import org.jxmpp.jid.BareJid;
import org.jxmpp.jid.EntityBareJid;
import org.jxmpp.jid.impl.JidCreate;
import org.jxmpp.util.XmppStringUtils;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;

import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ACCENT;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ACCENT_DARK;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.INPUT_BG;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.MAIN_BG;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ON_AVAILABLE;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ON_AWAY;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.ON_DND;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT_DIM;
import static org.jivesoftware.spark.ui.stalks.STalksWorkspace.TEXT_MUTED;

/**
 * "Add contact" dialog. The user types only the username; the server domain is appended silently
 * (never shown). Before the "Adicionar" card is offered, the typed name is checked against the
 * server so that only accounts that actually exist on Openfire can be added.
 *
 * Existence check: this Openfire has no user-search service, and vCard/disco return
 * service-unavailable for every JID, so neither can tell a real account from a typo. The one probe
 * that does distinguish them is XEP-0012 Last Activity (jabber:iq:last): a registered account -
 * even offline and not subscribed - answers with a result or a "forbidden" error, while an unknown
 * account answers "service-unavailable"/"item-not-found". See {@link #existenceOf(BareJid)}.
 */
public class STalksAddContactDialog {

    static final String FONT = "Segoe UI";

    /** Outcome of the server-side existence probe. */
    private enum Existence { EXISTS, MISSING, UNKNOWN }

    private final JDialog dialog;
    private final JTextField field;
    private final JPanel resultArea = new JPanel();
    private final Timer debounce;
    /** Guards against a slow check overwriting the result of a newer keystroke. */
    private int checkToken = 0;

    /** The dialog currently on screen, if any. Keeps only one "Adicionar contato" window open at a time. */
    private static STalksAddContactDialog current;

    public static void show(Frame parent) {
        // If one is already open, bring it to the front instead of stacking another copy.
        if (current != null && current.dialog.isShowing()) {
            current.dialog.toFront();
            current.dialog.requestFocus();
            current.field.requestFocusInWindow();
            return;
        }
        current = new STalksAddContactDialog(parent);
        current.open();
    }

    private STalksAddContactDialog(Frame parent) {
        dialog = new JDialog(parent, "Adicionar contato", false);
        // Dispose on close so a later click opens a fresh dialog rather than reviving a hidden one.
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(MAIN_BG);
        root.setBorder(new EmptyBorder(18, 20, 18, 20));

        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel title = label("Adicionar contato", TEXT, Font.BOLD, 18);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel hint = label("Digite o nome de usuário e pressione Enter.", TEXT_DIM, Font.PLAIN, 12);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(title);
        header.add(Box.createVerticalStrut(4));
        header.add(hint);
        root.add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 12));
        center.setOpaque(false);

        STalksWorkspace.RoundPanel searchBox = new STalksWorkspace.RoundPanel(INPUT_BG, 8);
        searchBox.setLayout(new BorderLayout(8, 0));
        searchBox.setBorder(new EmptyBorder(9, 12, 9, 12));
        field = new JTextField();
        field.setOpaque(false);
        field.setBorder(null);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setFont(new Font(FONT, Font.PLAIN, 14));
        field.putClientProperty("JTextField.placeholderText", "Nome de usuário");
        searchBox.add(STalksWorkspace.icon("search", TEXT_DIM, 16), BorderLayout.WEST);
        searchBox.add(field, BorderLayout.CENTER);
        searchBox.setPreferredSize(new Dimension(420, 40));
        center.add(searchBox, BorderLayout.NORTH);

        resultArea.setOpaque(false);
        resultArea.setLayout(new BoxLayout(resultArea, BoxLayout.Y_AXIS));
        center.add(resultArea, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);

        debounce = new Timer(350, e -> evaluate(false));
        debounce.setRepeats(false);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { debounce.restart(); }
        });
        // Enter checks the server immediately and adds the contact when it exists.
        field.addActionListener(e -> { debounce.stop(); evaluate(true); });

        dialog.setContentPane(root);
        dialog.setMinimumSize(new Dimension(460, 190));
        dialog.pack();
    }

    private void open() {
        dialog.setLocationRelativeTo(dialog.getParent());
        dialog.setVisible(true);
        dialog.toFront();
        field.requestFocusInWindow();
    }

    /**
     * Resolves the typed username, verifies the account exists on the server, then shows either a
     * result card (with an "Adicionar" button) or a "not found" message.
     *
     * @param addImmediately when true (Enter), an existing contact is added right away.
     */
    private void evaluate(final boolean addImmediately) {
        final String typed = field.getText().trim();
        final BareJid jid = resolve(typed);
        resultArea.removeAll();

        if (jid == null) {
            repack();
            return;
        }

        // Already a contact? Answer locally, no network round-trip.
        final Roster roster = SparkManager.getRoster();
        if (roster != null && roster.getEntry(jid) != null) {
            resultArea.add(hintRow("\"" + typed + "\" já está nos seus contatos.", TEXT_MUTED));
            repack();
            return;
        }

        resultArea.add(hintRow("Verificando…", TEXT_DIM));
        repack();

        final int token = ++checkToken;
        new SwingWorker() {
            Existence result;
            @Override public Object construct() {
                result = existenceOf(jid);
                return null;
            }
            @Override public void finished() {
                if (token != checkToken) {
                    return; // superseded by a newer query
                }
                resultArea.removeAll();
                switch (result) {
                    case EXISTS:
                        resultArea.add(resultCard(jid, typed, "Usuário encontrado", TEXT_MUTED));
                        if (addImmediately) {
                            addContact(jid, null);
                        }
                        break;
                    case UNKNOWN:
                        // Server did not answer clearly; let the user add on their own judgement.
                        resultArea.add(resultCard(jid, typed, "Não foi possível confirmar no servidor.", ON_AWAY));
                        break;
                    case MISSING:
                    default:
                        resultArea.add(hintRow("Nenhum usuário \"" + typed + "\" encontrado no servidor.", ON_DND));
                        break;
                }
                repack();
            }
        }.start();
    }

    private JComponent resultCard(BareJid jid, String typed, String subtitle, Color subColor) {
        final String local = jid.getLocalpartOrNull() != null ? jid.getLocalpartOrNull().toString() : typed;

        STalksWorkspace.RoundPanel card = new STalksWorkspace.RoundPanel(INPUT_BG, 8);
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(new EmptyBorder(8, 10, 8, 10));
        card.setMaximumSize(new Dimension(9999, 58));

        // No presence dot: we have no subscription to this JID yet, so its online state is unknown.
        card.add(new STalksWorkspace.Avatar(STalksWorkspace.initials(local), STalksWorkspace.avatarColor(local), 40, null), BorderLayout.WEST);

        JPanel txt = new JPanel();
        txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        JLabel nm = label(local, TEXT, Font.BOLD, 15);
        nm.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = label(subtitle, subColor, Font.PLAIN, 12);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        txt.add(Box.createVerticalGlue());
        txt.add(nm);
        txt.add(sub);
        txt.add(Box.createVerticalGlue());
        card.add(txt, BorderLayout.CENTER);

        final JButton add = new JButton("Adicionar");
        add.setFont(new Font(FONT, Font.BOLD, 13));
        add.setForeground(Color.WHITE);
        add.setBackground(ACCENT);
        add.setFocusPainted(false);
        add.setBorder(new EmptyBorder(7, 16, 7, 16));
        add.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        add.addActionListener(e -> addContact(jid, add));
        JPanel east = new JPanel(new GridBagLayout());
        east.setOpaque(false);
        east.add(add);
        card.add(east, BorderLayout.EAST);
        return card;
    }

    private JComponent hintRow(String text, Color color) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(4, 2, 4, 2));
        p.add(label(text, color, Font.PLAIN, 13));
        return p;
    }

    /** Resolves typed text to a bare JID, silently appending the server domain when no @ is present. */
    private BareJid resolve(String input) {
        if (input == null) return null;
        String jid = input.trim();
        if (jid.isEmpty() || jid.startsWith("@")) return null;
        try {
            // Append the domain BEFORE escaping. UserManager.escapeJID throws on a bare localpart
            // (jxmpp's parseLocalpart returns null when there is no '@'), so it must see user@domain;
            // that is why typing just the name used to show nothing until an @domain was added.
            if (!jid.contains("@")) {
                jid = jid + "@" + SparkManager.getConnection().getXMPPServiceDomain();
            }
            jid = UserManager.escapeJID(jid);
            return JidCreate.bareFrom(jid);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Probes whether {@code jid} is a registered account, using XEP-0012 Last Activity.
     *
     * Openfire answers jabber:iq:last for a real account - even one that is offline and that we are
     * not subscribed to - either with a result or with a "forbidden" error (it hides the details but
     * confirms the account). An account that does not exist yields "service-unavailable" or
     * "item-not-found". Anything else (network trouble, no reply) is reported as {@link
     * Existence#UNKNOWN} so a transient failure never blocks adding a valid user.
     */
    private Existence existenceOf(BareJid jid) {
        final EntityBareJid ejid = jid.asEntityBareJidIfPossible();
        if (ejid == null) {
            return Existence.MISSING;
        }
        try {
            LastActivityManager.getInstanceFor(SparkManager.getConnection()).getLastActivity(ejid);
            return Existence.EXISTS; // a real result means the account is there
        } catch (XMPPException.XMPPErrorException e) {
            final StanzaError error = e.getStanzaError();
            final StanzaError.Condition c = error != null ? error.getCondition() : null;
            if (c == StanzaError.Condition.service_unavailable
                || c == StanzaError.Condition.item_not_found
                || c == StanzaError.Condition.remote_server_not_found
                || c == StanzaError.Condition.remote_server_timeout
                || c == StanzaError.Condition.gone) {
                return Existence.MISSING;
            }
            // forbidden, not-authorized, subscription-required, etc. - the server acknowledged a real JID.
            return Existence.EXISTS;
        } catch (Exception e) {
            Log.warning("STalksAddContactDialog: could not verify " + jid, e);
            return Existence.UNKNOWN;
        }
    }

    /** Sends the subscription request and adds the contact to the roster (no group, no nickname). */
    private void addContact(final BareJid jid, final JButton button) {
        if (button != null) {
            button.setEnabled(false);
            button.setText("Adicionando…");
            button.setBackground(ACCENT_DARK);
        }
        new SwingWorker() {
            @Override
            public Object construct() {
                try {
                    final Roster roster = SparkManager.getRoster();
                    final String nickname = XmppStringUtils.parseLocalpart(jid.toString());
                    final String[] noGroups = new String[0];
                    if (roster.isSubscriptionPreApprovalSupported()) {
                        try {
                            roster.preApproveAndCreateEntry(jid, nickname, noGroups);
                            return Boolean.TRUE;
                        } catch (SmackException.FeatureNotSupportedException ignored) {
                            // fall through to the regular subscription request
                        }
                    }
                    roster.createItemAndRequestSubscription(jid, nickname, noGroups);
                    return Boolean.TRUE;
                } catch (Exception e) {
                    Log.error("STalksAddContactDialog: unable to add " + jid, e);
                    return Boolean.FALSE;
                }
            }

            @Override
            public void finished() {
                boolean ok = Boolean.TRUE.equals(get());
                if (button != null) {
                    if (ok) {
                        button.setText("Adicionado ✓");
                        button.setBackground(ON_AVAILABLE);
                    } else {
                        button.setText("Erro");
                        button.setEnabled(true);
                        button.setBackground(ACCENT);
                    }
                } else {
                    checkToken++; // cancel any pending result render
                    resultArea.removeAll();
                    resultArea.add(hintRow(ok ? "Contato adicionado ✓" : "Não foi possível adicionar.",
                        ok ? ON_AVAILABLE : ON_DND));
                    repack();
                }
            }
        }.start();
    }

    private void repack() {
        resultArea.revalidate();
        resultArea.repaint();
        dialog.pack();
    }

    private static JLabel label(String text, Color fg, int style, int size) {
        JLabel l = new JLabel(text);
        l.setForeground(fg);
        l.setFont(new Font(FONT, style, size));
        return l;
    }
}
