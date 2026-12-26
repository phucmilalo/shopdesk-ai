package com.shopdesk.shop;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface ShopRepository extends JpaRepository<Shop, Long> {

    Optional<Shop> findByPublicKey(String publicKey);
}
