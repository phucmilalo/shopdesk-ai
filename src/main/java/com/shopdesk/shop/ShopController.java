package com.shopdesk.shop;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ShopController {

    /** Khách chỉ cần biết tên shop. */
    record PublicShop(String name) {
    }

    record ShopResponse(String name, String publicKey) {
    }

    private final ShopService shops;

    ShopController(ShopService shops) {
        this.shops = shops;
    }

    @GetMapping("/api/public/shops/{key}")
    PublicShop publicInfo(@PathVariable String key) {
        return new PublicShop(shops.getByPublicKey(key).getName());
    }

    /** Nhân viên lấy publicKey để ghép thành link chat gửi cho khách. */
    @GetMapping("/api/shop")
    ShopResponse current() {
        Shop shop = shops.getCurrent();
        return new ShopResponse(shop.getName(), shop.getPublicKey());
    }
}
