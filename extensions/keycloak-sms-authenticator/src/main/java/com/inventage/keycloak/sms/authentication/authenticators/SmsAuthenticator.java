package com.inventage.keycloak.sms.authentication.authenticators;

import com.inventage.keycloak.sms.authentication.SmsChallengeHelper;
import com.inventage.keycloak.sms.authentication.SmsCodeConfiguration;
import com.inventage.keycloak.sms.authentication.SmsCodeValidationResult;
import com.inventage.keycloak.sms.authentication.requireactions.SmsRequiredAction;
import com.inventage.keycloak.sms.gateway.SmsRateLimitedException;
import com.inventage.keycloak.sms.models.credential.SmsCredentialModel;
import com.inventage.keycloak.sms.theme.SmsTextService;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.authenticators.util.AuthenticatorUtils;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.credential.OTPCredentialModel;
import org.keycloak.models.utils.FormMessage;

import static com.inventage.keycloak.sms.Constants.INPUT_ID_CODE;
import static com.inventage.keycloak.sms.Constants.SMS_CHALLENGE_TEMPLATE_NAME;
import static com.inventage.keycloak.sms.authentication.SmsCodeValidationResult.EMPTY;
import static com.inventage.keycloak.sms.authentication.SmsCodeValidationResult.EXPIRED;
import static com.inventage.keycloak.sms.authentication.SmsCodeValidationResult.VALID;

/**
 * SMS second-factor authenticator. Sends an SMS code and validates the user's input.
 * <p>
 * Brute force protection follows the same pattern as Keycloak's built-in OTP authenticator:
 * lockout is checked in {@link #action}, and invalid credentials are reported via
 * {@link AuthenticationFlowContext#failureChallenge}. Since Keycloak 26.6 the framework no longer counts these failures
 * for the {@code sms} category, so failures are registered explicitly with the OTP category via
 * {@link SmsChallengeHelper#registerFailedAttempt}. Success is reported with the OTP credential type, so Keycloak resets
 * the failures once the whole login completes, not in the middle of the flow.
 */
public class SmsAuthenticator implements Authenticator {

    private static final String MOBILE_NUMBER_ATTRIBUTE = "mobileNumber";
    private static final Logger LOGGER = Logger.getLogger(SmsAuthenticator.class);
    private static final String SMS_SENT_NOTE = "smsSent";
    private static final String SMS_NOTE_VALUE = "true";
    private static final String REALM_ATTRIBUTE = "realm";
    private static final String SHOW_PHONE_NUMBER_ATTRIBUTE = "showPhoneNumber";
    private static final String SMS_RESENT_INFO_ATTRIBUTE = "smsResent";

    private final SmsTextService smsTextService;

    public SmsAuthenticator(SmsTextService smsTextService) {
        this.smsTextService = smsTextService;
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        try {
            final String mobileNumber = SmsChallengeHelper.getMobileNumber(context.getUser())
                    .orElseThrow(() -> new IllegalStateException("no mobile number configured for user"));
            final SmsCodeConfiguration smsCodeConfiguration = new SmsCodeConfiguration(context.getAuthenticatorConfig().getConfig());

            final String smsSent = context.getAuthenticationSession().getAuthNote(SMS_SENT_NOTE);
            String smsError = null;
            if (smsSent == null) {
                try {
                    SmsChallengeHelper.sendSmsChallenge(mobileNumber, smsCodeConfiguration, context.getAuthenticationSession(), context.getSession(), context.getUser(), smsTextService);
                }
                catch (SmsRateLimitedException e) {
                    LOGGER.warn("authenticate: SMS sending was rate limited", e);
                    smsError = "smsAuthSmsRateLimited";
                }
                context.getAuthenticationSession().setAuthNote(SMS_SENT_NOTE, SMS_NOTE_VALUE);
            }
            final LoginFormsProvider form = context.form()
                    .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                    .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                    .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber);
            if (smsError != null) {
                form.setError(smsError);
            }
            context.challenge(form.createForm(SMS_CHALLENGE_TEMPLATE_NAME));
        }
        catch (Exception e) {
            LOGGER.error("error while sending sms", e);
            context.failureChallenge(
                    AuthenticationFlowError.INTERNAL_ERROR,
                    context.form().setError("smsAuthSmsNotSent")
                            .createErrorPage(Response.Status.INTERNAL_SERVER_ERROR));
        }
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        final String bruteForceError = AuthenticatorUtils.getDisabledByBruteForceEventError(context, context.getUser());
        if (bruteForceError != null) {
            context.getEvent().user(context.getUser());
            context.getEvent().error(bruteForceError);
            final String mobileNumber = SmsChallengeHelper.getMobileNumber(context.getUser()).orElse("");
            final SmsCodeConfiguration smsCodeConfiguration = new SmsCodeConfiguration(context.getAuthenticatorConfig().getConfig());
            context.forceChallenge(context.form()
                    .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                    .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                    .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber)
                    .addError(new FormMessage(INPUT_ID_CODE, SmsChallengeHelper.disabledByBruteForceError(bruteForceError)))
                    .createForm(SMS_CHALLENGE_TEMPLATE_NAME));
            return;
        }

        final MultivaluedMap<String, String> formParams = context.getHttpRequest().getDecodedFormParameters();
        if (SmsChallengeHelper.isResendSms(formParams)) {
            final String mobileNumber = SmsChallengeHelper.getMobileNumber(context.getUser())
                    .orElseThrow(() -> new IllegalStateException("no mobile number configured for user"));
            final SmsCodeConfiguration smsCodeConfiguration = new SmsCodeConfiguration(context.getAuthenticatorConfig().getConfig());
            try {
                SmsChallengeHelper.sendSmsChallenge(mobileNumber, smsCodeConfiguration, context.getAuthenticationSession(), context.getSession(), context.getUser(), smsTextService);
                context.challenge(context.form()
                        .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                        .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                        .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber)
                        .setAttribute(SMS_RESENT_INFO_ATTRIBUTE, true)
                        .createForm(SMS_CHALLENGE_TEMPLATE_NAME));
            }
            catch (SmsRateLimitedException e) {
                LOGGER.warn("action: SMS resend was rate limited", e);
                context.challenge(context.form()
                        .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                        .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                        .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber)
                        .setError("smsAuthSmsRateLimited")
                        .createForm(SMS_CHALLENGE_TEMPLATE_NAME));
            }
            catch (Exception e) {
                LOGGER.error("error while sending sms", e);
                context.failureChallenge(
                        AuthenticationFlowError.INTERNAL_ERROR,
                        context.form().setError("smsAuthSmsNotSent")
                                .createErrorPage(Response.Status.INTERNAL_SERVER_ERROR));
            }
            return;
        }

        final String enteredCode = context.getHttpRequest().getDecodedFormParameters().getFirst(INPUT_ID_CODE);
        validate(enteredCode, context);
    }

    private void validate(String enteredCode, AuthenticationFlowContext context) {
        final SmsCodeValidationResult result = SmsChallengeHelper.validateCode(enteredCode, context.getAuthenticationSession());
        if (result == VALID) {
            context.success(OTPCredentialModel.TYPE);
            return;
        }

        final String mobileNumber = SmsChallengeHelper.getMobileNumber(context.getUser())
                .orElseThrow(() -> new IllegalStateException("no mobile number configured for user"));
        final SmsCodeConfiguration smsCodeConfiguration = new SmsCodeConfiguration(context.getAuthenticatorConfig().getConfig());

        if (result == EMPTY || result == EXPIRED) {
            // No code entered, or correct but expired — show the form again, don't count as brute force failure.
            context.forceChallenge(context.form()
                    .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                    .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                    .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber)
                    .addError(new FormMessage(INPUT_ID_CODE, result.messageKey()))
                    .createForm(SMS_CHALLENGE_TEMPLATE_NAME));
            return;
        }

        final AuthenticationExecutionModel execution = context.getExecution();
        if (execution.isRequired()) {
            SmsChallengeHelper.registerFailedAttempt(context.getSession(), context.getUser());
            context.failureChallenge(AuthenticationFlowError.INVALID_CREDENTIALS,
                    context.form()
                            .setAttribute(REALM_ATTRIBUTE, context.getRealm())
                            .setAttribute(SHOW_PHONE_NUMBER_ATTRIBUTE, smsCodeConfiguration.getShowPhoneNumber(context.getAuthenticatorConfig()))
                            .setAttribute(MOBILE_NUMBER_ATTRIBUTE, mobileNumber)
                            .addError(new FormMessage(INPUT_ID_CODE, result.messageKey()))
                            .createForm(SMS_CHALLENGE_TEMPLATE_NAME));
        }
        else if (execution.isConditional() || execution.isAlternative()) {
            context.attempted();
        }
    }

    @Override
    public boolean requiresUser() {
        return true;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return user.credentialManager()
                .getStoredCredentialsByTypeStream(SmsCredentialModel.TYPE).findAny().isPresent();
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
        user.addRequiredAction(SmsRequiredAction.PROVIDER_ID);
    }

    @Override
    public void close() {
    }
}
