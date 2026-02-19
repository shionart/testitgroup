package com.testitgroup.checkstock.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrderController{
    private final OrderService orderService;
    private final IdemPotencyService idemPotencyService;

    /**
     * Create a new order.
     * If the given idempotency key is duplicate, return the previous response.
     * Otherwise, create a new order and save the response to the idempotency key.
     * Asumsi class OrderRequest sudah ada @ NotNull / min validation lainnya 
     * sebagai validasi submit form mandatory field
     * @param orderRequest the order request
     * @param idempotencyKey the idempotency key
     * @return the order response
     */
    @PostMapping("/orders")
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest orderRequest, @RequestHeader("idempotency-key") String idempotencyKey) {
        if(idemPotencyService.isDuplicate(idempotencyKey)) {
            return ResponseEntity.ok(idemPotencyService.getPreviousResponse(idempotencyKey)); 
        } else {
            OrderResponse orderResponse = orderService.createOrder(orderRequest);
            idemPotencyService.saveResponse(idempotencyKey, orderResponse);
            return ResponseEntity.ok(orderResponse);
        }
    }

    /**
     * Check if the given product id has enough stock with the given quantity
     * Digunakan FE untuk mengecek stock sebelum 
     * membuat order di field quantity (optional) 
     * @param productId the id of the product
     * @param quantity the quantity of the product to be checked
     * @return true if there is enough stock, false otherwise
     */
    @GetMapping("/check-stock")
    public boolean checkStock(@RequestParam("productId") Long productId, @RequestParam("quantity") Integer quantity) {
        return stockService.isStockAvailable(productId, quantity); 
    }
}
