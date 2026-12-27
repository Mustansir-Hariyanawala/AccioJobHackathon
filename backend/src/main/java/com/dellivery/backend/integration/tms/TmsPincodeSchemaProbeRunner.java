package com.dellivery.backend.integration.tms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
@ConditionalOnProperty(
        prefix = "dellivery.tms",
        name = "pincode-probe-enabled",
        havingValue = "true"
)
public class TmsPincodeSchemaProbeRunner implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(TmsPincodeSchemaProbeRunner.class);

    private final TmsClient tmsClient;

    @Value("${dellivery.tms.pincode-probe-value:400001}")
    private String probePincode;

    public TmsPincodeSchemaProbeRunner(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    @Override
    public void run(ApplicationArguments args) {

        try {
            log.info("Starting TMS pincode response inspection.");

            JsonNode response = tmsClient.checkPincode(probePincode);

            log.info("TMS pincode response: {}", response);

        } catch (Exception exception) {

            log.error(
                    "TMS pincode inspection failed. exceptionType={}",
                    exception.getClass().getSimpleName()
            );
        }
    }
}