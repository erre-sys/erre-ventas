package ec.com.erre.sales.domain;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Who buys. Texts are already trimmed; an optional one is null, never blank.
 *
 * @param phone digits, with an optional {@code +}
 * @param document cédula (10 digits) or RUC (13)
 * @param audit who created it; null for a customer that is not stored yet
 */
public record Customer(
        UUID id,
        String name,
        String phone,
        String document,
        String note,
        boolean active,
        Audit audit) {

    public static final int NAME_MAX = 80;
    public static final int NOTE_MAX = 200;
    public static final String PHONE = "\\+?[0-9]{7,15}";
    public static final String DOCUMENT = "[0-9]{10}([0-9]{3})?";

    private static final Pattern PHONE_PATTERN = Pattern.compile(PHONE);
    private static final Pattern DOCUMENT_PATTERN = Pattern.compile(DOCUMENT);

    public Customer {
        if (id == null) {
            throw new IllegalArgumentException("Customer id is required");
        }
        if (name == null || name.isBlank() || name.length() > NAME_MAX) {
            throw new IllegalArgumentException("Customer name is required, up to " + NAME_MAX);
        }
        if (phone != null && !PHONE_PATTERN.matcher(phone).matches()) {
            throw new IllegalArgumentException("Customer phone is digits, 7 to 15");
        }
        if (document != null && !DOCUMENT_PATTERN.matcher(document).matches()) {
            throw new IllegalArgumentException("Customer document is 10 or 13 digits");
        }
        if (note != null && (note.isBlank() || note.length() > NOTE_MAX)) {
            throw new IllegalArgumentException("Customer note is up to " + NOTE_MAX);
        }
    }
}
