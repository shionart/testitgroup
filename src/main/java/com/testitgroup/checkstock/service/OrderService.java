package com.testitgroup.checkstock.service;

import javax.management.Notification;

@Service
@Slf4j //gunakan lombok untuk logging
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final StockService stockService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final ShippingService shippingService;
    /**
     * Create a new order.
     * First, save the order to database to get the order id.
     * Then, check if the given product id has enough stock with the given quantity.
     * If the stock is not available, throw a BusinessException with error code {@link ERROR_CODE#STOCK_NOT_AVAILABLE}.
     * If the stock is available, proceed with the order creation.
     * If an exception occurs during the order creation, catch the exception and set the order status to FAILED.
     * Send a failed order notification to the user with the error code.
     * Return an OrderResponse with the data response.
     * @param orderRequest the order request
     * @return the order response
     */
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
}
