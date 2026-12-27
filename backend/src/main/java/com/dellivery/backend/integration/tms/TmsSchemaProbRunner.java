
package com.dellivery.backend.integration.tms;

import tools.jackson.databind.JsonNode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Profile("tms-probe")
@Component
@ConditionalOnProperty(
        prefix = "dellivery.tms",
        name = "schema-probe-enabled",
        havingValue = "true"
)
public class TmsSchemaProbRunner implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(TmsSchemaProbRunner.class);

    private final TmsClient tmsClient;

    public TmsSchemaProbRunner(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    @Override
    public void run(ApplicationArguments args) {

        try {

            JsonNode response = tmsClient.getNdrPage(
                    "open",
                    1,
                    50
            );

            if (response == null) {
                log.warn("TMS returned an empty response body.");
                return;
            }

            log.info(
                    "TMS root type: {}, root fields: {}",
                    response.getNodeType(),
                    getFieldNames(response)
            );

            if (response.isObject()) {

                log.info(
                        "Does response contain next_page: {}",
                        response.has("next_page")
                );
            }

            inspectCollections(response, "$", 0);

            log.info("TMS schema probe completed successfully.");

        } catch (Exception exception) {

            // Do not log response bodies, customer details or credentials.
            log.error(
                    "TMS schema probe failed. Exception type: {}",
                    exception.getClass().getSimpleName()
            );
        }
    }

    private void inspectCollections(
            JsonNode node,
            String path,
            int depth
    ) {

        if (node == null || depth > 3) {
            return;
        }

        if (node.isArray()) {

            if (node.isEmpty()) {
                log.info("Array found at {} with zero elements.", path);
                return;
            }

            JsonNode first = node.get(0);

            log.info(
                    "Collection path: {}, count: {}, first item fields: {}",
                    path,
                    node.size(),
                    getFieldNames(first)
            );

            if (first != null && first.isObject()) {

                first.properties().forEach(entry -> {

                    JsonNode value = entry.getValue();

                    if (value.isObject()) {

                        log.info(
                                "Nested object fields at {}.{}: {}",
                                path,
                                entry.getKey(),
                                getFieldNames(value)
                        );

                    } else if (value.isArray()) {

                        inspectCollections(
                                value,
                                path + "." + entry.getKey(),
                                depth + 1
                        );
                    }
                });
            }

            return;
        }

        if (node.isObject()) {

            node.properties().forEach(entry -> {

                JsonNode value = entry.getValue();

                if (value.isArray() || value.isObject()) {

                    inspectCollections(
                            value,
                            path + "." + entry.getKey(),
                            depth + 1
                    );
                }
            });
        }
    }

    private List<String> getFieldNames(JsonNode node) {

        List<String> fields = new ArrayList<>();

        if (node != null && node.isObject()) {
            node.propertyNames().forEach(fields::add);
        }

        return fields;
    }
}
