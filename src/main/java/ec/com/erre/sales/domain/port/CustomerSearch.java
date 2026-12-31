package ec.com.erre.sales.domain.port;

/**
 * The filters of the list of customers; a null one does not filter.
 *
 * @param text part of the name, the phone or the document
 */
public record CustomerSearch(
        String text, Boolean active, Boolean withBalance, int page, int size) {}
