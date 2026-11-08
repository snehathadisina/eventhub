package com.eventhub.eventhub_backend.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class EventContextBuilder {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, h:mm a", Locale.ENGLISH);

    private final long holdMinutes;

    public EventContextBuilder(@Value("${app.payment.hold-minutes:10}") long holdMinutes) {
        this.holdMinutes = holdMinutes;
    }

    /** What we know about the event. It has no "current time" in it, so it can be part of a cache key. */
    public String facts(EventFacts f) {
        StringBuilder out = new StringBuilder();
        out.append("Title: ").append(oneLine(f.title())).append('\n');
        out.append("Category: ").append(orNotGiven(f.category())).append('\n');
        out.append("Starts: ").append(f.start().format(WHEN)).append('\n');
        out.append("Ends: ").append(f.end() == null ? "The end time was not given" : f.end().format(WHEN)).append('\n');
        out.append("Place: ").append(place(f.venue(), f.city())).append('\n');
        out.append("Organizer: ").append(oneLine(f.organizerName())).append('\n');
        out.append("Description:\n").append(description(f.description())).append("\n\n");

        out.append("Tickets:\n");
        if (f.tickets().isEmpty()) {
            out.append("- No tickets are on sale yet\n");
        }
        for (EventFacts.TicketFact t : f.tickets()) {
            out.append("- ").append(oneLine(t.name())).append(": ").append(money(t.price())).append(", ")
                    .append(t.available() == 0
                            ? "sold out (a waiting list is open)"
                            : t.available() + " of " + t.total() + " left")
                    .append('\n');
        }
        return out.toString().trim();
    }

    /** True statements about how EventHub works. Only things the site really does. */
    public String siteRules() {
        return """
                - Anyone can browse events. Booking needs a free EventHub account.
                - You can book up to 10 tickets in one booking.
                - Paid tickets are held for %d minutes while you pay, then they are released.
                - When a ticket type is sold out you can join its waiting list. If someone cancels, people on the list are offered the tickets in order.
                - You can cancel a booking until the event starts. A paid booking is refunded to the card.
                - Tickets are QR codes shown under My tickets. Each QR code works once at the entrance.
                - Every event page has buttons to add the event to Google Calendar or download an .ics file.
                """.formatted(holdMinutes).trim();
    }

    // The organizer wrote the description, so it is treated as data: tags that could end our fence are removed
    private String description(String text) {
        if (text == null || text.isBlank()) {
            return "No description was given.";
        }
        String cleaned = text.trim().replaceAll("(?i)</?\\s*(event|site_rules|question)\\s*>", "");
        return cleaned.length() > 2000 ? cleaned.substring(0, 2000) + "..." : cleaned;
    }

    private String place(String venue, String city) {
        String place = Stream.of(venue, city)
                .filter(part -> part != null && !part.isBlank())
                .map(this::oneLine)
                .collect(Collectors.joining(", "));
        return place.isEmpty() ? "The place was not given" : place;
    }

    private String money(BigDecimal price) {
        if (price == null || price.signum() == 0) {
            return "Free";
        }
        return "₹" + price.stripTrailingZeros().toPlainString();
    }

    private String orNotGiven(String value) {
        return value == null || value.isBlank() ? "Not given" : oneLine(value);
    }

    private String oneLine(String value) {
        return value == null ? "" : value.replaceAll("(?i)</?\\s*(event|site_rules|question)\\s*>", "")
                .replaceAll("\\s+", " ").trim();
    }
}