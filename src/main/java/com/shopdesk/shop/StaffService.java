package com.shopdesk.shop;

import java.util.List;

import com.shopdesk.common.CurrentShop;
import org.springframework.stereotype.Service;

@Service
public class StaffService {

    private final UserService users;
    private final CurrentShop currentShop;

    StaffService(UserService users, CurrentShop currentShop) {
        this.users = users;
        this.currentShop = currentShop;
    }

    public List<StaffResponse> list() {
        return users.findByShop(currentShop.shopId()).stream().map(StaffResponse::from).toList();
    }

    /** Vai trò luôn là AGENT, nên không ai tự tạo thêm chủ shop qua API này được. */
    public StaffResponse add(AddStaffRequest request) {
        User user = users.create(
                currentShop.shopId(), request.email(), request.fullName(), request.password(), Role.AGENT);
        return StaffResponse.from(user);
    }
}
