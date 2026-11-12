package com.eventhub.eventhub_backend.ai;

import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

@Component
public class DateRangeResolver {

    public record Range(LocalDate from, LocalDate to) {}

    private static final Range ANY = new Range(null, null);

    /** Turns a phrase like THIS_WEEKEND into real dates. Unknown phrases mean "no date filter". */
    public Range resolve(String when, LocalDate today) {
        if (when == null) {
            return ANY;
        }
        return switch (when) {
            case "TODAY" -> new Range(today, today);
            case "TOMORROW" -> new Range(today.plusDays(1), today.plusDays(1));
            case "THIS_WEEKEND" -> weekendOf(today);
            case "NEXT_WEEKEND" -> weekendOf(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)));
            case "THIS_WEEK" -> new Range(today, today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)));
            case "NEXT_WEEK" -> {
                LocalDate monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                yield new Range(monday, monday.plusDays(6));
            }
            case "THIS_MONTH" -> new Range(today, today.with(TemporalAdjusters.lastDayOfMonth()));
            case "NEXT_MONTH" -> {
                LocalDate first = today.with(TemporalAdjusters.firstDayOfNextMonth());
                yield new Range(first, first.with(TemporalAdjusters.lastDayOfMonth()));
            }
            default -> ANY;
        };
    }

    // Saturday and Sunday of the week that contains (or follows) the given day
    private Range weekendOf(LocalDate day) {
        if (day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return new Range(day, day);
        }
        LocalDate saturday = day.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        return new Range(saturday, saturday.plusDays(1));
    }
}