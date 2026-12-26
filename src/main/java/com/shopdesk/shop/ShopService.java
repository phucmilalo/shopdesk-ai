package com.shopdesk.shop;

import java.util.UUID;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {

    private final ShopRepository shops;
    private final CurrentShop currentShop;

    ShopService(ShopRepository shops, CurrentShop currentShop) {
        this.shops = shops;
        this.currentShop = currentShop;
    }

    @Transactional
    public Shop create(String name) {
        return shops.save(new Shop(name.strip(), UUID.randomUUID().toString()));
    }

    public Shop getByPublicKey(String publicKey) {
        return shops.findByPublicKey(publicKey).orElseThrow(() -> new NotFoundException("Không tìm thấy shop"));
    }

    public Shop getCurrent() {
        return shops.findById(currentShop.shopId()).orElseThrow();
    }
}
