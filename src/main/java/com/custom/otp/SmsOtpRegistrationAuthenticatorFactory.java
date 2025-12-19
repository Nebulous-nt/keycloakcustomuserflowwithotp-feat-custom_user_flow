package com.custom.otp;

import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

public class SmsOtpRegistrationAuthenticatorFactory implements AuthenticatorFactory {

    public static final String PROVIDER_ID = "sms-registration-otp";

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "SMS OTP (Registration)";
    }

    @Override
    public String getHelpText() {
        return "Disables user and requires SMS OTP during registration.";
    }

    @Override
    public String getReferenceCategory() {
        return "otp";
    }

    @Override
    public boolean isConfigurable() {
        return false;
    }

    @Override
    public AuthenticationExecutionModel.Requirement[] getRequirementChoices() {
        return new AuthenticationExecutionModel.Requirement[] {
                AuthenticationExecutionModel.Requirement.REQUIRED,
                AuthenticationExecutionModel.Requirement.DISABLED
        };
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return List.of();
    }

    @Override
    public Authenticator create(KeycloakSession session) {
        return new SmsOtpRegistrationAuthenticator();
    }

    @Override
    public void init(Config.Scope config) {
        // Read from keycloak.conf
        java.util.Properties props = new java.util.Properties();

        String bootstrap = config.get("kafka-bootstrap-servers");
        if (bootstrap != null)
            props.put("bootstrap.servers", bootstrap);

        String topic = config.get("kafka-otp-topic");
        if (topic != null)
            props.put("otp.topic", topic);

        String acks = config.get("kafka-acks");
        if (acks != null)
            props.put("acks", acks);

        String retries = config.get("kafka-retries");
        if (retries != null)
            props.put("retries", retries);

        KafkaProducerProvider.configure(props);
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
        // when keycloak closes, close the kafka producer too
        KafkaProducerProvider.close();
    }
}
