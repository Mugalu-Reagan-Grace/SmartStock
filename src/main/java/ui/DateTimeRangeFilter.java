package ui;

import java.awt.FlowLayout;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Date/time bounds with common day, week, month, custom, and all-time presets. */
final class DateTimeRangeFilter extends JPanel {
    private static final String CUSTOM = "Custom range";
    private static final String ALL_TIME = "All time";

    private final JComboBox<String> period = new JComboBox<>(new String[] {
        ALL_TIME, "Today", "This week", "This month", CUSTOM
    });
    private final DateTimePicker from = new DateTimePicker("start date and time");
    private final DateTimePicker through = new DateTimePicker("end date and time");
    private Runnable changeListener = () -> { };
    private boolean applyingPreset;

    DateTimeRangeFilter() {
        super(new FlowLayout(FlowLayout.LEFT, 6, 0));
        period.setToolTipText("Quickly select a day, week, month, or custom date/time range");
        add(new JLabel("Period:"));
        add(period);
        add(new JLabel("From:"));
        add(from);
        add(new JLabel("Through:"));
        add(through);
        period.addActionListener(event -> applyPreset());
        from.addPropertyChangeListener("value", event -> onBoundChanged());
        through.addPropertyChangeListener("value", event -> onBoundChanged());
    }

    private void applyPreset() {
        if (applyingPreset) return;
        String selected = (String) period.getSelectedItem();
        LocalDateTime start = null;
        LocalDateTime end = null;
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
        LocalDate today = now.toLocalDate();
        if ("Today".equals(selected)) {
            start = today.atStartOfDay();
            end = now;
        } else if ("This week".equals(selected)) {
            start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
            end = now;
        } else if ("This month".equals(selected)) {
            start = today.withDayOfMonth(1).atStartOfDay();
            end = now;
        }
        applyingPreset = true;
        from.setValue(start);
        through.setValue(end);
        applyingPreset = false;
        changeListener.run();
    }

    private void onBoundChanged() {
        if (applyingPreset) return;
        if (!CUSTOM.equals(period.getSelectedItem())) {
            applyingPreset = true;
            period.setSelectedItem(CUSTOM);
            applyingPreset = false;
            changeListener.run();
        } else {
            changeListener.run();
        }
    }

    void setChangeListener(Runnable listener) {
        changeListener = listener == null ? () -> { } : listener;
    }

    LocalDateTime fromValue() {
        return from.getValue();
    }

    LocalDateTime throughValue() {
        return through.getValue();
    }

    DateTimePicker fromPicker() {
        return from;
    }

    DateTimePicker throughPicker() {
        return through;
    }

    JComboBox<String> periodSelector() {
        return period;
    }

    void setRange(LocalDateTime start, LocalDateTime end) {
        applyingPreset = true;
        period.setSelectedItem(CUSTOM);
        from.setValue(start);
        through.setValue(end);
        applyingPreset = false;
        changeListener.run();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (period != null) period.setEnabled(enabled);
        if (from != null) from.setEnabled(enabled);
        if (through != null) through.setEnabled(enabled);
    }
}
