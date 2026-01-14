package com.custom.otp;

import jakarta.ws.rs.core.MultivaluedMap;

import org.keycloak.authentication.FormAction;
import org.keycloak.authentication.FormContext;
import org.keycloak.authentication.ValidationContext;
import org.keycloak.events.Errors;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.utils.FormMessage;

import java.util.List;

public class SmsOtpRegistrationFormAction implements FormAction {

    private static final String PHONE_ATTR = "PhoneNumber";

    @Override
    public void buildPage(FormContext context, LoginFormsProvider form) {
        // No execution needed for page build
    }

    @Override
    public void validate(ValidationContext context) {
        MultivaluedMap<String, String> formData = context.getHttpRequest().getDecodedFormParameters();
        String email = formData.getFirst(UserModel.EMAIL);
        String username = formData.getFirst(UserModel.USERNAME);
        String phone = formData.getFirst("PhoneNumber");

        if (phone == null || phone.isBlank()) {
            context.error(Errors.INVALID_REGISTRATION);
            context.validationError(formData, List.of(
                    new FormMessage("PhoneNumber", "Phone number required")));
            return;
        }

        phone = normalizePhone(phone);

        // delete unverified users, to prevent email already exists when registering
        KeycloakSession session = context.getSession();
        RealmModel realm = context.getRealm();

        var usersWithPhone = session.users()
        .searchForUserByUserAttributeStream(
                realm,
                "PhoneNumber",
                phone
        )
        .toList();

        if (!usersWithPhone.isEmpty()) {
            for (UserModel u : usersWithPhone) {
                String verified = u.getFirstAttribute("phone_verified");

                if ("true".equals(verified)) {
                    context.error(Errors.INVALID_REGISTRATION);
                    context.validationError(formData, List.of(
                            new FormMessage(PHONE_ATTR, "Phone number already in use")
                    ));
                    return;
                }

                session.users().removeUser(realm, u);
            }

        }

        UserModel existingUser = null;

        if (email != null && !email.isBlank()) {
            existingUser = session.users().getUserByEmail(realm, email);
        }
        if (existingUser == null && username != null && !username.isBlank()) {
            existingUser = session.users().getUserByUsername(realm, username);
        }

        if (existingUser != null) {
            // Check if this is unfinished registration
            String isVerified = existingUser.getFirstAttribute("phone_verified");
            if (!"true".equals(isVerified)) {
                // Delete the unfinished user so registration can proceed
                session.users().removeUser(realm, existingUser);
            }
        }

        context.success();
    }

    @Override
    public void success(FormContext context) {
        var formData = context.getHttpRequest().getDecodedFormParameters();
        String phone = formData.getFirst("PhoneNumber");

        if (context.getUser() != null && phone != null) {
            context.getUser().setSingleAttribute("PhoneNumber", phone);
        }
    }

    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
    }

    @Override
    public void close() {
    }

    private String normalizePhone(String phone) {
        return phone.trim().replaceAll("\\s+", "");
    }
}
