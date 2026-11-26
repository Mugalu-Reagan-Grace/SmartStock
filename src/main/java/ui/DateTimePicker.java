package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingUtilities;

/** Reusable optional local date-and-time selector for report filters. */
public final class DateTimePicker extends JPanel {
    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final JLabel valueLabel = new JLabel("Not set");
    private final JButton chooseButton = new JButton("Choose...");
    private final JButton clearButton = new JButton("Clear");
    private LocalDateTime value;

    public DateTimePicker(String title) {
        super(new FlowLayout(FlowLayout.LEFT, 5, 0));
        setName(title);
        add(valueLabel);
        add(chooseButton);
        add(clearButton);
        setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        chooseButton.addActionListener(event -> showPicker());
        clearButton.addActionListener(event -> setValue(null));
        clearButton.setToolTipText("Remove this date/time bound");
        chooseButton.setToolTipText("Choose a date and time");
    }

    public LocalDateTime getValue() {
        return value;
    }

    public void setValue(LocalDateTime value) {
        LocalDateTime previous = this.value;
        this.value = value;
        valueLabel.setText(value == null ? "Not set" : DISPLAY_FORMAT.format(value));
        firePropertyChange("value", previous, value);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (valueLabel != null) valueLabel.setEnabled(enabled);
        if (chooseButton != null) chooseButton.setEnabled(enabled);
        if (clearButton != null) clearButton.setEnabled(enabled);
    }

    private void showPicker() {
        LocalDateTime initial = value == null ? LocalDateTime.now().withSecond(0).withNano(0) : value;
        JSpinner date = new JSpinner(new SpinnerDateModel(
                toDate(initial), null, null, java.util.Calendar.DAY_OF_MONTH));
        JSpinner time = new JSpinner(new SpinnerDateModel(
                toDate(initial), null, null, java.util.Calendar.MINUTE));
        date.setEditor(new JSpinner.DateEditor(date, "yyyy-MM-dd"));
        time.setEditor(new JSpinner.DateEditor(time, "HH:mm"));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        controls.add(new JLabel("Date:"));
        controls.add(date);
        controls.add(new JLabel("Time:"));
        controls.add(time);

        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Choose " + getName(), JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setLayout(new BorderLayout(8, 10));
        dialog.add(new JLabel("Choose a date and time (24-hour clock)."), BorderLayout.NORTH);
        dialog.add(controls, BorderLayout.CENTER);

        JButton apply = new JButton("Apply");
        JButton clear = new JButton("Clear");
        JButton cancel = new JButton("Cancel");
        apply.addActionListener(event -> {
            try {
                date.commitEdit();
                time.commitEdit();
                LocalDate selectedDate = toLocalDate((Date) date.getValue());
                LocalTime selectedTime = toLocalTime((Date) time.getValue());
                setValue(LocalDateTime.of(selectedDate, selectedTime));
                dialog.dispose();
            } catch (ParseException e) {
                javax.swing.JOptionPane.showMessageDialog(dialog,
                        "Enter a valid date and time.", "Invalid date/time",
                        javax.swing.JOptionPane.ERROR_MESSAGE);
            }
        });
        clear.addActionListener(event -> {
            setValue(null);
            dialog.dispose();
        });
        cancel.addActionListener(event -> dialog.dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(clear);
        actions.add(cancel);
        actions.add(apply);
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.getRootPane().setDefaultButton(apply);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private static Date toDate(LocalDateTime value) {
        return Date.from(value.atZone(ZoneId.systemDefault()).toInstant());
    }

    private static LocalDate toLocalDate(Date value) {
        return value.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private static LocalTime toLocalTime(Date value) {
        return value.toInstant().atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0);
    }
}
