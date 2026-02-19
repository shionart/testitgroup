package com.testitgroup.checkstock.service;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentService {
    private final PaymentGateway paymentGateway;
    private final PaymentRepository paymentRepository;
    private final ExternalPaymentGateway externalPaymentGateway;
    private final invoiceService invoiceService;

     /* Create an invoice for the order.
     * 
     * @param order the order to be invoiced
     * @return the created invoice
     */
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

    /**
     * Validate and process the payment for the given invoice.
     * If the payment method is invalid or declined, throw a PaymentFailedException.
     * If the payment gateway is unavailable, retry the payment 3 times with a backoff delay of 2 seconds.
     * If the payment still fails after retries, log a critical failure and throw a PaymentFailedException.
     * @param invoice the invoice to be validated and processed
     */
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
    /**
     * Recover from a payment failure by logging a critical failure and throwing a PaymentFailedException.
     * This method is called after the retry policy has been exhausted.
     * @param e the exception thrown during the retry process
     * @param invoice the invoice that failed to be processed
     */
        @Recover
    public void recoverPaymentFailure(Exception e, Invoice invoice) {
        // Log critical failure
        throw new PaymentFailedException("Payment system unavailable after retries");
    }
}
