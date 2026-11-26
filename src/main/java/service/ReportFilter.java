package service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/** Optional location and inclusive date/time bounds used when building reports. */
public final class ReportFilter {
    private final String location;
    private final LocalDateTime fromDateTime;
    private final LocalDateTime throughDateTime;

    /** Keeps date-only callers compatible and includes the full end date. */
    public ReportFilter(String location, LocalDate fromDate, LocalDate throughDate) {
        this(location,
                fromDate == null ? null : fromDate.atStartOfDay(),
                throughDate == null ? null : throughDate.atTime(LocalTime.MAX),
                true);
    }

    private ReportFilter(String location, LocalDateTime fromDateTime,
            LocalDateTime throughDateTime, boolean ignored) {
        String normalizedLocation = location != null && location.isBlank() ? null : location;
        if (fromDateTime != null && throughDateTime != null
                && fromDateTime.isAfter(throughDateTime)) {
            throw new ValidationException("The start date and time must be on or before the end date and time.");
        }
        this.location = normalizedLocation;
        this.fromDateTime = fromDateTime;
        this.throughDateTime = throughDateTime;
    }

    public static ReportFilter withDateTimes(String location, LocalDateTime from, LocalDateTime through) {
        return new ReportFilter(location, from, through, true);
    }

    public static ReportFilter all() {
        return new ReportFilter(null, null, null);
    }

    public String location() {
        return location;
    }

    public LocalDate fromDate() {
        return fromDateTime == null ? null : fromDateTime.toLocalDate();
    }

    public LocalDate throughDate() {
        return throughDateTime == null ? null : throughDateTime.toLocalDate();
    }

    public LocalDateTime fromDateTime() {
        return fromDateTime;
    }

    public LocalDateTime throughDateTime() {
        return throughDateTime;
    }

    public boolean includesLocation(String recordLocation) {
        return location == null || location.equalsIgnoreCase(
                recordLocation == null ? "" : recordLocation.trim());
    }

    public boolean includesDate(LocalDate recordDate) {
        return (fromDate() == null || !recordDate.isBefore(fromDate()))
                && (throughDate() == null || !recordDate.isAfter(throughDate()));
    }

    public boolean includesTimestamp(LocalDateTime timestamp) {
        return (fromDateTime == null || !timestamp.isBefore(fromDateTime))
                && (throughDateTime == null || !timestamp.isAfter(throughDateTime));
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof ReportFilter filter)) return false;
        return Objects.equals(location, filter.location)
                && Objects.equals(fromDateTime, filter.fromDateTime)
                && Objects.equals(throughDateTime, filter.throughDateTime);
    }

    @Override
    public int hashCode() {
        return Objects.hash(location, fromDateTime, throughDateTime);
    }

    @Override
    public String toString() {
        return "ReportFilter[location=" + location + ", fromDateTime=" + fromDateTime
                + ", throughDateTime=" + throughDateTime + "]";
    }
}
