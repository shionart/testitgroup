package com.testitgroup.checkstock.service;

@Service
@Slf4j
@RequiredArgsConstructor
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final documentService documentService; 

    public Invoice createInvoice(Order order) {
        Invoice invoice = new Invoice();
        invoice.setOrder(order);
        invoice.setInvoiceDate(LocalDate.now());
        invoice.setTotalPrice(order.getTotalPrice());
        invoice.setPaymentMethod(order.getPaymentMethod());
        documentService.generateInvoiceDocument(invoice); //generate dokumen invoice
        return invoiceRepository.save(invoice);
    }

}
