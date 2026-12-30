package com.shopdesk.shop;

public record StaffResponse(long id, String email, String fullName, Role role, boolean googleLinked) {

    static StaffResponse from(User user) {
        return new StaffResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                user.isGoogleLinked());
    }
}
