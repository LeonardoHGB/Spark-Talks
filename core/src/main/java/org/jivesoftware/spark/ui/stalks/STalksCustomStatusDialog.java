/**
 * Copyright (C) 2026 STalks. Licensed under the Apache License, Version 2.0.
 */
package org.jivesoftware.spark.ui.stalks;

import org.jivesoftware.smack.packet.Presence;
import org.jivesoftware.smack.packet.StanzaBuilder;
import org.jivesoftware.spark.SparkManager;
import org.jivesoftware.spark.util.log.Log;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Discord-style "Definir status personalizado" dialog: an optional emoji plus a short text,
 * applied as the XMPP presence status (so any client sees it). Keeps the current presence
 * mode/priority; only the status text changes.
 */
public class STalksCustomStatusDialog extends JDialog {

    /** BMP glyphs that render in Segoe UI (real emoji glyphs are unreliable in Swing). */
    private static final String[] EMOJIS = { "☕", "♫", "☎", "✈", "★", "♥", "⚽", "☂", "✎", "⌛" };

    private final JTextField statusField = new JTextField();
    private final JToggleButton[] emojiButtons = new JToggleButton[EMOJIS.length];
    private final Runnable onApplied;

    public static void show(Window owner, Runnable onApplied) {
        STalksCustomStatusDialog dialog = new STalksCustomStatusDialog(owner, onApplied);
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    private STalksCustomStatusDialog(Window owner, Runnable onApplied) {
        super(owner, "Status personalizado", ModalityType.APPLICATION_MODAL);
        this.onApplied = onApplied;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(STalksWorkspace.PROFILE_BG);
        root.setBorder(new EmptyBorder(18, 20, 18, 20));

        JLabel title = STalksWorkspace.label("Definir status personalizado", STalksWorkspace.TEXT, Font.BOLD, 16);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(title);
        root.add(Box.createVerticalStrut(12));

        JLabel emojiLabel = STalksWorkspace.label("EMOJI (OPCIONAL)", STalksWorkspace.TEXT_MUTED, Font.BOLD, 11);
        emojiLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(emojiLabel);
        root.add(Box.createVerticalStrut(6));
        root.add(emojiRow());
        root.add(Box.createVerticalStrut(14));

        JLabel textLabel = STalksWorkspace.label("STATUS", STalksWorkspace.TEXT_MUTED, Font.BOLD, 11);
        textLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(textLabel);
        root.add(Box.createVerticalStrut(6));
        root.add(inputRow());
        root.add(Box.createVerticalStrut(18));
        root.add(buttonRow());

        setContentPane(root);
        // Pre-fill with the current custom status, if any.
        try {
            Presence current = SparkManager.getWorkspace().getStatusBar().getPresence();
            String status = current != null ? current.getStatus() : null;
            if (status != null) {
                prefill(status.trim());
            }
        } catch (Exception e) {
            Log.debug("STalksCustomStatusDialog: could not read current status: " + e);
        }
        getRootPane().setDefaultButton(null);
        pack();
        setResizable(false);
    }

    private void prefill(String status) {
        for (int i = 0; i < EMOJIS.length; i++) {
            if (status.startsWith(EMOJIS[i])) {
                emojiButtons[i].setSelected(true);
                statusField.setText(status.substring(EMOJIS[i].length()).trim());
                return;
            }
        }
        statusField.setText(status);
    }

    private JComponent emojiRow() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        ButtonGroup group = new ButtonGroup() {
            @Override
            public void setSelected(ButtonModel model, boolean selected) {
                // Allow deselecting the current emoji (plain ButtonGroup forbids it).
                if (!selected && getSelection() == model) {
                    clearSelection();
                    return;
                }
                super.setSelected(model, selected);
            }
        };
        for (int i = 0; i < EMOJIS.length; i++) {
            JToggleButton b = new JToggleButton(EMOJIS[i]);
            b.setFont(new Font(STalksWorkspace.FONT, Font.PLAIN, 18));
            b.setForeground(STalksWorkspace.TEXT);
            b.setBackground(STalksWorkspace.PROFILE_CARD);
            b.setFocusPainted(false);
            b.setBorder(new EmptyBorder(6, 10, 6, 10));
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            group.add(b);
            emojiButtons[i] = b;
            row.add(b);
        }
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        return row;
    }

    private JComponent inputRow() {
        STalksWorkspace.RoundPanel pill = new STalksWorkspace.RoundPanel(STalksWorkspace.INPUT_BG, 8);
        pill.setLayout(new BorderLayout());
        pill.setBorder(new EmptyBorder(9, 12, 9, 12));
        pill.setAlignmentX(Component.LEFT_ALIGNMENT);
        pill.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        pill.setPreferredSize(new Dimension(360, 40));
        statusField.setOpaque(false);
        statusField.setBorder(null);
        statusField.setForeground(STalksWorkspace.TEXT);
        statusField.setCaretColor(STalksWorkspace.TEXT);
        statusField.setFont(new Font(STalksWorkspace.FONT, Font.PLAIN, 13));
        statusField.putClientProperty("JTextField.placeholderText", "No que você está pensando?");
        statusField.addActionListener(e -> apply());
        pill.add(statusField, BorderLayout.CENTER);
        return pill;
    }

    private JComponent buttonRow() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(flatButton("Limpar status", STalksWorkspace.PROFILE_CARD, STalksWorkspace.TEXT_MUTED, this::clear));
        row.add(flatButton("Cancelar", STalksWorkspace.PROFILE_CARD, STalksWorkspace.TEXT, this::dispose));
        row.add(flatButton("Salvar", STalksWorkspace.ACCENT, Color.WHITE, this::apply));
        return row;
    }

    private JButton flatButton(String text, Color bg, Color fg, Runnable action) {
        JButton b = new JButton(text);
        b.setFont(new Font(STalksWorkspace.FONT, Font.BOLD, 13));
        b.setForeground(fg);
        b.setBackground(bg);
        b.setFocusPainted(false);
        b.setBorder(new EmptyBorder(8, 16, 8, 16));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> action.run());
        return b;
    }

    private String selectedEmoji() {
        for (int i = 0; i < EMOJIS.length; i++) {
            if (emojiButtons[i].isSelected()) {
                return EMOJIS[i];
            }
        }
        return null;
    }

    private void apply() {
        String emoji = selectedEmoji();
        String text = statusField.getText().trim();
        String status;
        if (emoji != null && !text.isEmpty()) {
            status = emoji + " " + text;
        } else if (emoji != null) {
            status = emoji;
        } else {
            status = text;
        }
        applyStatus(status.isEmpty() ? null : status);
    }

    private void clear() {
        applyStatus(null);
    }

    /** Rebuilds the presence with the current mode/priority and the new status text. */
    private void applyStatus(String status) {
        try {
            Presence current = SparkManager.getWorkspace().getStatusBar().getPresence();
            Presence.Mode mode = current != null && current.getMode() != null ? current.getMode() : Presence.Mode.available;
            int priority = current != null ? current.getPriority() : 1;
            Presence presence = StanzaBuilder.buildPresence()
                .ofType(Presence.Type.available)
                .setMode(mode)
                .setPriority(priority)
                .setStatus(status)
                .build();
            SparkManager.getSessionManager().changePresence(presence);
        } catch (Exception e) {
            Log.warning("STalksCustomStatusDialog: could not apply status", e);
        }
        dispose();
        if (onApplied != null) {
            onApplied.run();
        }
    }
}
