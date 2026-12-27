
package com.dellivery.backend.integration.tms;

import com.dellivery.backend.integration.tms.dto.TmsNdrPage;
import com.dellivery.backend.integration.tms.dto.TmsNdrRecord;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import java.util.ArrayList;
import java.util.List;

@Component
public class TmsNdrMapper {

    public TmsNdrPage toPage(JsonNode root) {

        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(
                    "Invalid TMS response: expected JSON object"
            );
        }

        JsonNode data = root.get("data");

        if (data == null || !data.isArray()) {
            throw new IllegalArgumentException(
                    "Invalid TMS response: data must be an array"
            );
        }

        int page = requiredInt(root, "page");
        int perPage = requiredInt(root, "per_page");
        long total = requiredLong(root, "total");

        JsonNode nextPageNode = root.get("next_page");

        Integer nextPage = null;

        if (nextPageNode != null && !nextPageNode.isNull()) {

            try {

                nextPage = Integer.parseInt(
                        nextPageNode.asText()
                );

                if (nextPage <= page) {
                    throw new IllegalArgumentException(
                            "Invalid TMS pagination: next_page "
                                    + "must be greater than current page"
                    );
                }

            } catch (NumberFormatException exception) {

                throw new IllegalArgumentException(
                        "Invalid TMS response: next_page must be numeric",
                        exception
                );
            }
        }

        List<TmsNdrRecord> records = new ArrayList<>();

        for (JsonNode item : data) {
            records.add(toRecord(item));
        }

        return new TmsNdrPage(
                page,
                perPage,
                total,
                nextPage,
                List.copyOf(records)
        );
    }

    private TmsNdrRecord toRecord(JsonNode item) {

        JsonNode customer = item.get("customer");
        JsonNode address = item.get("address");

        String attemptedAt = text(item, "attempted_at");

        return new TmsNdrRecord(

                requiredText(item, "ndr_id"),
                requiredText(item, "awb"),
                requiredText(item, "brand"),

                requiredText(item, "reason_code"),
                text(item, "courier_remark"),

                integer(item, "attempt_no", 1),
                parseInstant(attemptedAt),

                text(item, "payment_mode"),
                decimal(item, "cod_amount"),

                text(customer, "name"),
                text(customer, "phone"),
                text(customer, "preferred_language"),

                text(address, "line1"),
                text(address, "city"),
                text(address, "pincode")
        );
    }

    private String requiredText(JsonNode node, String field) {

        String value = text(node, field);

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Required TMS field missing: " + field
            );
        }

        return value;
    }

    private String text(JsonNode node, String field) {

        if (node == null) {
            return null;
        }

        JsonNode value = node.get(field);

        if (value == null || value.isNull()) {
            return null;
        }

        return value.asText();
    }

    private int requiredInt(JsonNode node, String field) {

        String value = requiredText(node, field);

        try {
            int result = Integer.parseInt(value);

            if (result < 1) {
                throw new NumberFormatException();
            }

            return result;

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Invalid numeric field: " + field,
                    exception
            );
        }
    }

    private long requiredLong(JsonNode node, String field) {

        String value = requiredText(node, field);

        try {
            long result = Long.parseLong(value);

            if (result < 0) {
                throw new NumberFormatException();
            }

            return result;

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Invalid numeric field: " + field,
                    exception
            );
        }
    }

    private Integer integer(
            JsonNode node,
            String field,
            int defaultValue
    ) {

        String value = text(node, field);

        if (value == null) {
            return defaultValue;
        }

        try {
            return Integer.parseInt(value);

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Invalid integer field: " + field,
                    exception
            );
        }
    }

    private BigDecimal decimal(
            JsonNode node,
            String field
    ) {

        String value = text(node, field);

        if (value == null) {
            return null;
        }

        try {
            return new BigDecimal(value);

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Invalid decimal field: " + field,
                    exception
            );
        }
    }

    private Instant parseInstant(String value) {

        if (value == null) {
            return null;
        }

        try {
            return OffsetDateTime.parse(value).toInstant();

        } catch (DateTimeParseException exception) {

            throw new IllegalArgumentException(
                    "Invalid TMS attempted_at timestamp",
                    exception
            );
        }
    }
}
