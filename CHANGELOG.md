# Changelog

All notable changes to this project will be documented in this file. The changes should be categorized under one of
these sections: Added, Changed, Deprecated, Removed, Fixed or Security.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.10.0]-202612091032-79-01d6eae

### Changed

- Bump Keycloak version to 26.8.2
- Wrong SMS codes are reported to Keycloak's brute force protection with the OTP category, because the SMS code is a
  second factor. No reconfiguration is needed, but note:
  - Wrong codes count towards "Max login failures" (temporary lockout), as before.
  - They now also count towards "Max secondary auth failures" (permanent lockout) if the realm sets it. The setting is
    off by default (0). SMS and OTP share this counter.
  - A correct SMS code is reported with the OTP credential type. A "Condition - credential" step configured for `otp`
    therefore also matches an SMS login.
  - A correct code resets the failure counters when the whole login completes, not right after the SMS step.
- Submitting an empty code is no longer counted as a failed attempt.

### Fixed

- `NoSuchMethodError` for `BruteForceProtector.failedLogin` in `sms-verify` on Keycloak 26.6 and later.
- Wrong SMS codes during login were not counted by brute force protection on Keycloak 26.6 and later, because Keycloak
  ignores failures of the `sms` category. After this update, users can be locked out by wrong SMS codes again.
- An accepted SMS code could be used again within the same login.
- `sms-verify` accepted the code of the preceding SMS login instead of sending its own SMS. A login followed by
  `sms-verify` now sends two SMS.

## [1.5.0]-202603061542-68-ec381d1

### Added

- Brute force protection for the SMS authenticator and the required actions ([#16](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/16)).

## [1.4.0]-202603041530-65-bdc756d

### Added

- Required action `sms-verify` to verify a phone number provisioned by an admin, without the phone number entry
  screen ([#14](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/14)).
- SMS authenticator step in the registration flow of the test realm, for setting up the phone number during
  registration ([#14](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/14)).

### Changed

- Bump Keycloak version to 26.5.4 and keycloak-config-cli to 6.4.1 ([#15](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/15)).
- SMS code and phone number validation errors are provided as per-field errors via `messagesPerField`
  ([#14](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/14)).
- The phone number validation config applies to `sms-config` only ([#14](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/14)).
- Improved phone entry template and cleaned up the themes ([#14](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/14)).

## [1.3.0]-202603021357-59-c23d10a

### Added

- Phone number validation with a configurable regex and a format hint ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).
- Phone numbers are cleaned to E.164 format, including Swiss local and international formats ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).
- Explicit button to resend the SMS ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).
- Handling of HTTP 429 rate limiting from SMS gateways ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).

### Changed

- Refreshing the page no longer resends the SMS ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).
- Cleaner POMs and corrected SCM and license URLs for publishing to Maven Central ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).

### Fixed

- Parent theme of the `inventage` account theme (`keycloak.v3`) ([#13](https://github.com/keycloak-competence-center/keycloak-sms-authenticator/pull/13)).

## [1.2.0]-202602101339-55-72e9215

- Merge keycloak-custom, bumping the Keycloak version to 26.5.2.
- Update the workflows and actions to be analogous to keycloak-database-userstorage for publishing with maven central.

## [1.1.0]-202509261212-15-53e6f2a

### Changed

- Bump Keycloak version 26.3.5
- Freemarker templates `login-sms.ftl` and `config-sms.ftl` renamed to [keycloak-sms-authenticator_login-sms.ftl](./extensions/keycloak-sms-authenticator/src/main/resources/theme-resources/templates/keycloak-sms-authenticator_login-sms.ftl) and [keycloak-sms-authenticator_sms-config.ftl](./extensions/keycloak-sms-authenticator/src/main/resources/theme-resources/templates/keycloak-sms-authenticator_sms-config.ftl)

## 	1.0.0-202506271419-7-a251f6e

- Initial version

[1.10.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.9.0...1.10.0
[1.5.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.4.0...1.5.0
[1.4.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.3.0...1.4.0
[1.3.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.2.0...1.3.0
[1.2.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.1.0...1.2.0
[1.1.0]: https://github.com/keycloak-competence-center/keycloak-sms-authenticator/compare/1.0.0...1.1.0
