package com.testitgroup.checkstock.service;


@Service
@Slf4j
@RequiredArgsConstructor
public class StockService {
    private final StockRepository stockRepository;

    /**
     * Check if the given product id has enough stock with the given quantity
     * 
     * @param productId the id of the product
     * @param quantity the quantity of the product to be checked
     * @return true if there is enough stock, false otherwise
     */
    public boolean isStockAvailable(Long productId, Integer quantity) {
        if (cacheService.getStock(productId) != null) { //using redis as cache, lebih reliable untuk cek stock berulang dari FE
            return cacheService.getStock(productId) >= quantity;
        }else{
            Stock stock = stockRepository.findByProductId(productId); //tetap cek ke database jika cache kosong, untuk memastikan data stock terbaru
            cacheService.setStock(productId, stock.getQuantity());
            return stock != null && stock.getQuantity() >= quantity;
        }
    }
}
