package com.shopdesk.shop;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findByShopIdOrderById(Long shopId);

    Optional<User> findByGoogleSubAndRole(String googleSub, Role role);

    boolean existsByGoogleSubAndIdNot(String googleSub, Long id);

    @Modifying
    @Query("update User u set u.googleSub = :googleSub where u.id = :id and u.role = OWNER")
    int linkGoogle(long id, String googleSub);
}
