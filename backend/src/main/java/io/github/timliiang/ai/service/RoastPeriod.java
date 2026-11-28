package io.github.timliiang.ai.service;

import io.github.timliiang.common.exception.BadRequestException;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

// The ?period= of a taste roast: a month ("2026-10") or a year ("2026"), as a half-open date range
// [start, end), so "is this date in it" is start <= d < end with no end-of-month arithmetic.
//
// key is the canonical form, used as the cache key: "2026-1" and "2026-01" can't become two entries,
// because only the four-digit and seven-character forms parse at all.
public record RoastPeriod(String key, String label, LocalDate start, LocalDate end) {

    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    public static RoastPeriod parse(String period) {
        String p = period == null ? "" : period.strip();
        try {
            if (p.matches("\\d{4}")) {
                Year year = Year.parse(p);
                return new RoastPeriod(p, p, year.atDay(1), year.plusYears(1).atDay(1));
            }
            if (p.matches("\\d{4}-\\d{2}")) {
                YearMonth month = YearMonth.parse(p);
                return new RoastPeriod(p, month.format(MONTH_LABEL), month.atDay(1), month.plusMonths(1).atDay(1));
            }
        } catch (DateTimeParseException ignored) {
            // "2026-13": the right shape but not a real month. Same answer as any other bad input.
        }
        throw new BadRequestException("period must be a month like 2026-10 or a year like 2026");
    }

    public boolean contains(LocalDate date) {
        return !date.isBefore(start) && date.isBefore(end);
    }
}
