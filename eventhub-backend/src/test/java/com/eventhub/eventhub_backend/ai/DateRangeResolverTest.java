package com.eventhub.eventhub_backend.ai;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DateRangeResolverTest {

    private final DateRangeResolver resolver = new DateRangeResolver();

    private static final LocalDate THURSDAY = LocalDate.of(2026, 11, 12);

    private void assertRange(DateRangeResolver.Range range, String from, String to) {
        assertThat(range.from()).isEqualTo(LocalDate.parse(from));
        assertThat(range.to()).isEqualTo(LocalDate.parse(to));
    }

    @Test
    void fromAThursday() {
        assertRange(resolver.resolve("TODAY", THURSDAY), "2026-11-12", "2026-11-12");
        assertRange(resolver.resolve("TOMORROW", THURSDAY), "2026-11-13", "2026-11-13");
        assertRange(resolver.resolve("THIS_WEEKEND", THURSDAY), "2026-11-14", "2026-11-15");
        assertRange(resolver.resolve("NEXT_WEEKEND", THURSDAY), "2026-11-21", "2026-11-22");
        assertRange(resolver.resolve("THIS_WEEK", THURSDAY), "2026-11-12", "2026-11-15");
        assertRange(resolver.resolve("NEXT_WEEK", THURSDAY), "2026-11-16", "2026-11-22");
        assertRange(resolver.resolve("THIS_MONTH", THURSDAY), "2026-11-12", "2026-11-30");
        assertRange(resolver.resolve("NEXT_MONTH", THURSDAY), "2026-12-01", "2026-12-31");
    }

    @Test
    void onASaturday_thisWeekendStartsToday() {
        LocalDate saturday = LocalDate.of(2026, 11, 14);

        assertRange(resolver.resolve("THIS_WEEKEND", saturday), "2026-11-14", "2026-11-15");
        assertRange(resolver.resolve("NEXT_WEEKEND", saturday), "2026-11-21", "2026-11-22");
    }

    @Test
    void onASunday_thisWeekendIsJustToday() {
        LocalDate sunday = LocalDate.of(2026, 11, 15);

        assertRange(resolver.resolve("THIS_WEEKEND", sunday), "2026-11-15", "2026-11-15");
        assertRange(resolver.resolve("THIS_WEEK", sunday), "2026-11-15", "2026-11-15");
    }

    @Test
    void nextMonthRollsOverTheYear() {
        assertRange(resolver.resolve("NEXT_MONTH", LocalDate.of(2026, 12, 20)), "2027-01-01", "2027-01-31");
    }

    @Test
    void anyAndUnknownMeanNoDateFilter() {
        assertThat(resolver.resolve("ANY", THURSDAY).from()).isNull();
        assertThat(resolver.resolve("SOMEDAY", THURSDAY).to()).isNull();
        assertThat(resolver.resolve(null, THURSDAY).from()).isNull();
    }
}