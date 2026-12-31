package ec.com.erre.sales.infrastructure.in.rest;

/**
 * Stable error identifiers for clients (contract: {@code Problem.code}). Titles and details are in
 * {@code messages.properties}, under {@code problem.<CODE>.title} and {@code
 * problem.<CODE>.detail}.
 */
enum ErrorCode {
    VALIDATION_FAILED,
    CREDIT_WITHOUT_CUSTOMER,
    ORDER_NOT_FOUND,
    ORDER_NOT_OPEN,
    CUSTOMER_NOT_FOUND,
    FORBIDDEN,
    UNSUPPORTED_MEDIA_TYPE
}
