package com.shopdesk.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.shopdesk.SampleShops;

/** Dữ liệu thật của một shop mẫu, để đối chiếu với những gì bot nói. orders: mã đơn và số điện thoại. */
record SampleData(Set<String> titles, Map<String, String> orders) {

    static SampleData of(String folder) {
        try {
            Map<String, String> orders = new TreeMap<>();
            for (String line : Files.readAllLines(Path.of("samples", folder, "orders.csv"))) {
                String[] cells = line.split(",");
                if (!cells[0].equals("code")) {
                    orders.put(cells[0].strip(), cells[1].strip());
                }
            }
            return new SampleData(SampleShops.documents(folder).keySet(), orders);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String document(String folder, String title) {
        try {
            return SampleShops.documents(folder).getOrDefault(title, "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Set<String> allPhones() {
        Set<String> phones = new HashSet<>();
        SampleShops.NAMES.keySet().forEach(folder -> phones.addAll(of(folder).orders().values()));
        return phones;
    }
}
