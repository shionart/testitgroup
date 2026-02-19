package com.testitgroup.checkstock.model.dto;

@Data
class OrderRequest{
    @NotNull(message = "Customer ID is required") // Validation
    private Long customerId;

    @NotNull(message = "Product ID is required") // Validation
    private List<Item> items; //productId, quantity
    
    @NotNull(message = "Payment method are required")
    private PaymentMethod paymentMethod;

    public static class Item {
        @NotNull(message = "Product ID is required")
        private Long productId;

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        private Integer quantity;
    }
}
