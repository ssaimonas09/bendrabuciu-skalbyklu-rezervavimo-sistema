import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.URLDecoder;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

final class RequestFields {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    private final Map<String, String> values = new HashMap<>();

    private RequestFields(String encoded) {
        if (encoded == null || encoded.isBlank()) return;
        for (String item : encoded.split("&")) {
            String[] pair = item.split("=", 2);
            String name = URLDecoder.decode(pair[0], UTF_8);
            String value = pair.length == 2 ? URLDecoder.decode(pair[1], UTF_8) : "";
            values.put(name, value);
        }
    }

    static RequestFields fromForm(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
        return new RequestFields(body);
    }

    static RequestFields fromQuery(HttpExchange exchange) {
        return new RequestFields(exchange.getRequestURI().getRawQuery());
    }

    String getOptionalField(String name) {
        return values.get(name);
    }

    String requireField(String name) {
        String value = getOptionalField(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Trūksta lauko: " + name);
        }
        return value;
    }

    LocalDate parseDate() {
        String value = requireField("date");
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Netinkama data. Pavyzdys – 2030-11-22.");
        }
    }

    LocalDateTime parseReservationStart() {
        LocalDate date = parseDate();
        String time = requireField("time");
        try {
            return date.atTime(LocalTime.parse(time.trim(), TIME_FORMAT));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Netinkamas laikas. Pavyzdys – 15:00.");
        }
    }
}
