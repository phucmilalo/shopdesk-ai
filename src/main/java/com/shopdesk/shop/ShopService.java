package com.shopdesk.shop;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {

    private final ShopRepository shops;

    ShopService(ShopRepository shops) {
        this.shops = shops;
    }

    @Transactional
    public Shop create(String name) {
        return shops.save(new Shop(name.strip(), UUID.randomUUID().toString()));
    }
}
