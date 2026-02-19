package com.testitgroup.checkstock.service;

import javax.xml.ws.ServiceMode;

@Service
@Slf4j
@RequiredArgsConstructor
public class ShippingService {
    private final ShippingRepository shippingRepository;
    private final RabbitMQService rabbitMQService;

    /**
     * Ship the order.
     * 
     * @param order the order to be shipped
     */
    public void shipOrder(Order order) {
        rabbitMQService.sendShippingRequest(order); //kirim request pengiriman ke RabbitMQ, proses retry akan dilakukan oleh consumer jika terjadi kegagalan pengiriman, failed will throw BusinessException dengan error code SHIPPING_FAILED
    }
}
