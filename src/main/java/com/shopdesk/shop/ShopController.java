package com.shopdesk.shop;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ShopController {

    /** Khách chỉ cần biết tên shop. */
    record PublicShop(String name) {
    }

    record ShopResponse(String name, String publicKey, boolean botEnabled) {
    }

    /** Boolean chứ không phải boolean: thiếu giá trị thì báo lỗi, không tự hiểu là tắt. */
    record BotSwitch(@NotNull Boolean enabled) {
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
        return new ShopResponse(shop.getName(), shop.getPublicKey(), shop.isBotEnabled());
    }

    @PutMapping("/api/shop/bot")
    @PreAuthorize("hasRole('OWNER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void switchBot(@Valid @RequestBody BotSwitch bot) {
        shops.setBotEnabled(bot.enabled());
    }
}
