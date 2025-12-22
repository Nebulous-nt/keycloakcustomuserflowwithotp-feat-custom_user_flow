package com.custom.otp;

import org.keycloak.Config;
import org.keycloak.authentication.RequiredActionFactory;
import org.keycloak.authentication.RequiredActionProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;

public class UnverifiedUserBlockerActionFactory implements RequiredActionFactory {

    public static final String PROVIDER_ID = "verify-phone-number";
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayText() {
        return "Verify Phone Number";
    }

    @Override
    public RequiredActionProvider create(KeycloakSession session) {
        return new UnverifiedUserBlockerAction();
    }

    @Override
    public void init(Config.Scope config) {
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
    }
}
