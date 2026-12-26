package com.shopdesk.order;

import java.util.List;

public record ImportResult(int imported, List<OrderCsv.RowError> errors) {
}
