package model;

/** Product and requested quantity entered into the point-of-sale cart. */
public record SaleLine(int productId, int quantity) {
}
