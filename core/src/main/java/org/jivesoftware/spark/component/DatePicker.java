/**
 * Copyright (C) 2026 Ignite Realtime Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jivesoftware.spark.component;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.text.DateFormat;
import java.text.ParseException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Date;
import java.util.Locale;

/**
 * A lightweight date picker consisting of a formatted text field and a calendar popup.
 * Replacement for the SwingX <code>JXDatePicker</code> (SwingX is unmaintained).
 */
public class DatePicker extends JPanel {

    private final JFormattedTextField editor;
    private final JPopupMenu popup;
    private final JPanel calendarPanel;
    private LocalDate lowerBound;
    private YearMonth displayedMonth = YearMonth.now();

    public DatePicker() {
        super(new BorderLayout(2, 0));

        editor = new JFormattedTextField(DateFormat.getDateInstance(DateFormat.SHORT));
        editor.setColumns(8);

        final JButton popupButton = new JButton("▾");
        popupButton.setMargin(new Insets(0, 4, 0, 4));
        popupButton.setFocusable(false);

        add(editor, BorderLayout.CENTER);
        add(popupButton, BorderLayout.EAST);

        calendarPanel = new JPanel(new BorderLayout(0, 4));
        calendarPanel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        popup = new JPopupMenu();
        popup.add(calendarPanel);

        popupButton.addActionListener(e -> showPopup());
    }

    /**
     * Returns the currently selected date, or null when the field is empty or unparseable.
     */
    public Date getDate() {
        try {
            editor.commitEdit();
        } catch (ParseException e) {
            return null;
        }
        final Object value = editor.getValue();
        return value instanceof Date ? (Date) value : null;
    }

    public void setDate(Date date) {
        editor.setValue(date);
        if (date != null) {
            displayedMonth = YearMonth.from(toLocalDate(date));
        }
    }

    /**
     * Disallows selection of dates before the provided one.
     */
    public void setLowerBound(Date date) {
        lowerBound = date == null ? null : toLocalDate(date);
    }

    private static LocalDate toLocalDate(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private void showPopup() {
        final Date current = getDate();
        displayedMonth = current != null ? YearMonth.from(toLocalDate(current)) : YearMonth.now();
        rebuildCalendar();
        popup.show(this, 0, getHeight());
    }

    private void rebuildCalendar() {
        calendarPanel.removeAll();

        final Locale locale = Locale.getDefault();

        final JButton previousButton = new JButton("◀");
        previousButton.setMargin(new Insets(0, 4, 0, 4));
        previousButton.setFocusable(false);
        previousButton.addActionListener(e -> {
            displayedMonth = displayedMonth.minusMonths(1);
            rebuildCalendar();
        });

        final JButton nextButton = new JButton("▶");
        nextButton.setMargin(new Insets(0, 4, 0, 4));
        nextButton.setFocusable(false);
        nextButton.addActionListener(e -> {
            displayedMonth = displayedMonth.plusMonths(1);
            rebuildCalendar();
        });

        final String monthTitle = displayedMonth.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, locale)
            + " " + displayedMonth.getYear();
        final JLabel monthLabel = new JLabel(monthTitle, SwingConstants.CENTER);

        final JPanel header = new JPanel(new BorderLayout());
        header.add(previousButton, BorderLayout.WEST);
        header.add(monthLabel, BorderLayout.CENTER);
        header.add(nextButton, BorderLayout.EAST);
        calendarPanel.add(header, BorderLayout.NORTH);

        final JPanel grid = new JPanel(new GridLayout(0, 7, 2, 2));
        final DayOfWeek firstDayOfWeek = WeekFields.of(locale).getFirstDayOfWeek();
        for (int i = 0; i < 7; i++) {
            final DayOfWeek day = firstDayOfWeek.plus(i);
            final JLabel dayLabel = new JLabel(day.getDisplayName(TextStyle.SHORT_STANDALONE, locale), SwingConstants.CENTER);
            dayLabel.setEnabled(false);
            grid.add(dayLabel);
        }

        final Date current = getDate();
        final LocalDate selected = current == null ? null : toLocalDate(current);
        final LocalDate firstOfMonth = displayedMonth.atDay(1);
        final int leadingBlanks = Math.floorMod(firstOfMonth.getDayOfWeek().getValue() - firstDayOfWeek.getValue(), 7);
        for (int i = 0; i < leadingBlanks; i++) {
            grid.add(new JLabel());
        }
        for (int dayOfMonth = 1; dayOfMonth <= displayedMonth.lengthOfMonth(); dayOfMonth++) {
            final LocalDate date = displayedMonth.atDay(dayOfMonth);
            final JButton dayButton = new JButton(String.valueOf(dayOfMonth));
            dayButton.setMargin(new Insets(2, 2, 2, 2));
            dayButton.setFocusable(false);
            if (lowerBound != null && date.isBefore(lowerBound)) {
                dayButton.setEnabled(false);
            }
            if (date.equals(selected)) {
                dayButton.setSelected(true);
                dayButton.putClientProperty("JButton.buttonType", "default");
            }
            dayButton.addActionListener(e -> {
                setDate(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()));
                popup.setVisible(false);
            });
            grid.add(dayButton);
        }
        calendarPanel.add(grid, BorderLayout.CENTER);

        calendarPanel.revalidate();
        popup.pack();
    }
}
