# Integration Flow – Refactor into Layered Architecture

This document describes the integration‑flow diagram from the assignment and shows how the logic was refactored into a clean, modular pseudo‑code using a layered architecture (Controller / Service / Repository).  
Additional concerns such as error handling, retries, idempotency, logging/observability are also explained.
---

## 1. Original Flow

The integration flow is:

1. **Submit order form**  
   - if form incomplete → notify customer to resubmit  
   - if form complete → receive order

2. **Receive order**  
   - check stock
     - if not in stock → cancel order
     - if in stock → issue invoice  

3. **Issue invoice** → **check payment method**
   - if payment invalid → notify customer
   - if payment valid → ship order and receive ordered goods

> ![screenshoot](ss.png)

---

## 2. Layered Pseudocode

We split responsibilities into **controllers**, **services** and **repositories**.

### Controller Layer
[Order Controller](src\main\java\com\testitgroup\checkstock\controller\OrderController.java)
```java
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
```
On controller level we handle the idempotency to return the previous response  that saved in cache if the key exist

### Service Layer
[Order Service](src\main\java\com\testitgroup\checkstock\service\OrderService.java)
```java
public OrderResponse createOrder(OrderRequest orderRequest) {
        Order order = orderRepository.save(orderRequest); //simpan order ke database terlebih dahulu, untuk mendapatkan order id yang akan digunakan untuk proses selanjutnya
        orderRepository.flush();
        try {
            order.getItems().forEach(item -> {
                if (!stockService.isStockAvailable(item.getProductId(), item.getQuantity())) {
                    log.info("Current Stock detail for product id {}: {}", item.getProductId(), stockService.getStock(item.getProductId())); //log detail stock untuk membantu debugging jika terjadi error stock tidak tersedia
                    throw BusinessException("Stock not available for product id: " + item.getProductId(), ERROR_CODE.STOCK_NOT_AVAILABLE);
                }
            });
            Invoice invoice = paymentService.createInvoice(order); //proses pembuatan invoice, failed will throw BusinessException with error code PAYMENT_FAILED
            order.setStatus(OrderStatus.SHIPPED);
            orderRepository.save(order);
            shippingService.shipOrder(order); //proses pengiriman order, async throw to consumer
        } catch (BusinessException e) {
            order.setStatus(OrderStatus.FAILED);
            orderRepository.save(order);
            notificationService.sendFailedOrderNotification(order, e.getErrorCode()); //kirim notifikasi ke user bahwa order gagal, pesan disesuaikan dengan error code
            return new OrderResponse(/* data response */);
        }
        catch (Exception e) {
            order.setStatus(OrderStatus.FAILED);
            orderRepository.save(order);
            notificationService.sendFailedOrderNotification(order, ERROR_CODE.UNKNOWN_ERROR); 
             return new OrderResponse(/* data response */);
        }
        return new OrderResponse(/* data response */);
    }
```

[Payment Service](src\main\java\com\testitgroup\checkstock\service\PaymentService.java)
```java
public Invoice createInvoice(Order order) {
        try {
            Invoice invoice = invoiceService.createInvoice(order);
            CheckPaymentMethod checkPaymentMethod = paymentGateway.checkPaymentMethod(order.getPaymentMethod());
            if (checkPaymentMethod.isValid()) {
                this.validateAndProcessPayment(invoice);
                return  invoice;//success invoice
            }else{
                log.error("Reason for payment failure from paymentgateway:{}", paymentGateway.getFailureReason()); //log detail alasan kegagalan pembayaran untuk membantu debugging
                throw new PaymentFailedException("Payment method invalid or declined");
            }
           
        } catch (PaymentException e) {
            log.error("Payment failed for order id {}: {}", order.getId(), e.getMessage());
            throw new BusinessException("Payment failed for order id: " + order.getId(), ERROR_CODE.PAYMENT_FAILED);
        }
    }

    @Retryable(
        value = { TimeoutException.class, NetworkException.class }, 
        maxAttempts = 3, 
        backoff = @Backoff(delay = 2000)
    )
    public void validateAndProcessPayment(Invoice invoice) {
        // Logic call ke Payment Gateway (Stripe/Xendit/Midtrans)
        boolean isValid = externalPaymentGateway.charge(invoice);//recommended untuk dilempar ke consumer async untuk proses retry yg lebih fleksibel
        if (!isValid) {
            throw new PaymentFailedException("Payment method invalid or declined");
        }
    }
```
In service layer we had 2 main component, all services layer were added Slf4j to add logging in between request-response.
1. Check stock from cache and add log to help in debug to crosscheck when stock is not available.
2. added custom exception to make every error clear on which response / notification, (the exception class handler isn't implemented here)
3. using default exception to handle other runtime / data error. 
4. in PaymentService create invoice is made one with the payment process to simplify the logic (much better to separate it tho)
5. The **RETRY** mechanism is implemented in-code for validateAndProcessPayment only to represent where the retry should be placed, in  reality it'll be much better if separated into async - consumer so the retry mechanism and logging to transactional db will be much faster and flexible. 
6. The notification is using rabbitmq to implement async - consumer for example
7. The shipping part should be implementing async - consumer too since there's option of 3rd party logistic and tracking feature for the completed scenario
7. I used Slf4j to handle logging easier since it can be configured on different layer without actually adding in-line code for log, as to where logging and observeability should be implemented there're many choices:
    - Every request & response to Our own API
    - Every request & response to Outsider / 3rd party API (for example hitting api to xendit to wholefully get information about the payment / validation)
    - The retry detailed attempt (to log failure rate)
    - stock validity related function (to debug & crosscheck with potential racing condition happened)
    - Shipping section, most probably using 3rd party and need to track the shipping itself

###Repository Layer
[Order Repository](src\main\java\com\testitgroup\checkstock\repository\OrderRepository.java)
```java
@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

	@Query("SELECT * FROM orders WHERE order_id = ?1")
	Order getOrder(Long orderId);
	
	@Modifying
	@Query("INSERT INTO orders (customer_id, product_id, quantity) VALUES (?1, ?2, ?3) RETURNING order_id")
	Long createOrder(Order order);
	
}
```
```java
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
```
Since in spring boot usually we use JPARepository for quick CRUD, there's nothing to add but i added some for the sake to represent what actually happened. The entity table Order more or less should be the same with OrderRequest but with STATUS column too.
