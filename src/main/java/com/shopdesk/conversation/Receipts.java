package com.shopdesk.conversation;

/** Bên kia đã nhận và đã xem tới tin số mấy. Tin có id nhỏ hơn hoặc bằng thì cũng đã nhận, đã xem. */
public record Receipts(long delivered, long seen) {
}
