package com.custom.otp;

import jakarta.ws.rs.core.MultivaluedMap;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.sessions.AuthenticationSessionModel;
import java.util.Random;
import java.util.UUID;

public class SmsOtpRegistrationAuthenticator implements Authenticator {

    public static final String OTP_NOTE = "sms_registration_otp";
    public static final String OTP_SENT = "sms_registration_otp_sent";
    public static final String CreatedAt = "created_at";

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        AuthenticationSessionModel authSession = context.getAuthenticationSession();
        UserModel user = context.getUser();

        if (user == null) {
            // get user from session if not in context
            user = authSession.getAuthenticatedUser();
        }

        if (user == null) {
            context.failure(AuthenticationFlowError.INVALID_USER);
            return;
        }

        // block them from accessing the page if they didnt complete OTP verification
        if (!"true".equals(authSession.getAuthNote(OTP_SENT))) {
            user.addRequiredAction("unverified-user-block");
            user.setSingleAttribute("phone_verified", "false");
            user.setSingleAttribute("last_otp_sent_timestamp", String.valueOf(System.currentTimeMillis()));
        }

        // CHECK IF RESUMING
        if ("true".equals(authSession.getAuthNote(OTP_SENT))) {
            context.challenge(context.form().createForm("sms-otp-form.ftl"));
            return;
        }

        // SEND OTP
        String phone = user.getFirstAttribute("phone_number");
        if (phone == null || phone.isBlank()) {
            context.failure(AuthenticationFlowError.INVALID_USER);
            return;
        }

        String request_id = authSession.getAuthNote("request_id");
        if (request_id == null) {
            request_id = UUID.randomUUID().toString();
            authSession.setAuthNote("request_id", request_id);
        }

        String otp = generateOtp();
        sendOtp(phone, otp, request_id);

        authSession.setAuthNote(OTP_NOTE, otp);
        authSession.setAuthNote(OTP_SENT, "true");
        authSession.setAuthNote(CreatedAt, String.valueOf(System.currentTimeMillis()));

        context.challenge(context.form().createForm("sms-otp-form.ftl"));
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        MultivaluedMap<String, String> formData = context.getHttpRequest().getDecodedFormParameters();

        // 5 minutes expiry time
        long expiryTimeMs = 5 * 60 * 1000;

        // 1 minute wait time
        long waitTimeMs = 60 * 1000;

        // add wait time for resend
        if (formData.containsKey("resend")) {
            String lastOtpTime = context.getUser().getFirstAttribute("last_otp_sent_timestamp");
            if (lastOtpTime != null) {
                try {
                    long lastSent = Long.parseLong(lastOtpTime);
                    if (System.currentTimeMillis() - lastSent < waitTimeMs) {
                        context.challenge(
                                context.form().setError("Please wait before resending").createForm("sms-otp-form.ftl"));
                        return;
                    }
                } catch (NumberFormatException e) {
                    // ignore invalid format, proceed to resend
                }
            }

            String phone = context.getUser().getFirstAttribute("phone_number");
            String request_id = context.getAuthenticationSession().getAuthNote("request_id");
            String otp = generateOtp();
            sendOtp(phone, otp, request_id);

            // Update User Attribute for persistent rate limiting
            context.getUser().setSingleAttribute("last_otp_sent_timestamp", String.valueOf(System.currentTimeMillis()));

            context.getAuthenticationSession().setAuthNote(OTP_NOTE, otp);
            context.getAuthenticationSession().setAuthNote(OTP_SENT, "true");
            context.getAuthenticationSession().setAuthNote(CreatedAt, String.valueOf(System.currentTimeMillis()));
            context.challenge(context.form().createForm("sms-otp-form.ftl"));
            return;
        }
        String inputOtp = formData.getFirst("otp_code");
        String storedOtp = context.getAuthenticationSession().getAuthNote(OTP_NOTE);

        boolean isExpired = (System.currentTimeMillis()
                - Long.parseLong(context.getAuthenticationSession().getAuthNote(CreatedAt))) > expiryTimeMs;

        if (isExpired) {
            // retry if OTP expired
            context.getAuthenticationSession().removeAuthNote(OTP_NOTE);
            context.getAuthenticationSession().removeAuthNote(OTP_SENT);
            // resend OTP again with button resend added
            context.challenge(
                    context.form()
                            .setError("OTP expired")
                            .createForm("sms-otp-form.ftl"));
            return;
        }

        if (storedOtp == null || !storedOtp.equals(inputOtp)) {
            // Retry if they give wrong OTP
            context.challenge(
                    context.form()
                            .setError("Invalid OTP code")
                            .createForm("sms-otp-form.ftl"));
            return;
        }

        // SUCCESS
        UserModel user = context.getUser();
        if (user == null) {
            user = context.getAuthenticationSession().getAuthenticatedUser();
        }

        if (user != null) {
            user.setSingleAttribute("phone_verified", "true");

            // remove login restrictions
            user.removeRequiredAction("unverified-user-block");
        }

        context.getAuthenticationSession().removeAuthNote(OTP_NOTE);
        context.getAuthenticationSession().removeAuthNote(OTP_SENT);

        context.success();
    }

    // Run even if user is disabled
    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public boolean configuredFor(KeycloakSession s, RealmModel r, UserModel u) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession s, RealmModel r, UserModel u) {
    }

    @Override
    public void close() {
    }

    private String generateOtp() {
        return String.format("%06d", new Random().nextInt(1_000_000));
    }

    private void sendOtp(String phone, String otp, String request_id) {
        try {
            KafkaProducerProvider.getInstance()
                    .send(new ProducerRecord<>(System.getenv().getOrDefault("KAFKA_OTP_TOPIC", "otp_registrations"),
                            request_id, phone + ":" + otp));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}