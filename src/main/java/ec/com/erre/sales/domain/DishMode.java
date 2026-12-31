package ec.com.erre.sales.domain;

/** How a dish of the catalog is made, as its recipe says. */
public enum DishMode {
    /** Produced ahead in batches (tandas): a sale takes its portions out of inventory. */
    BATCH,
    /** Made when it is served (al momento): a sale takes out its ingredients. */
    TO_ORDER
}
