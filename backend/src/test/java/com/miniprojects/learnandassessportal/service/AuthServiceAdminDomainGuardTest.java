package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * P-05: a populated {@code auth.admin-domains} used to grant ADMIN to every
 * address at that domain, including accounts created by the public
 * self-registration endpoint. Anyone who could receive mail at that domain
 * could therefore make themselves an admin. Domain-wide promotion is now inert
 * unless {@code auth.admin-domain-auto-promotion=true}; individual addresses in
 * {@code auth.admin-emails} still work either way.
 */
class AuthServiceAdminDomainGuardTest {

    private AuthService service(String adminEmails, String adminDomains, boolean domainPromotion) {
        AuthService service = new AuthService(
                mock(UserRepository.class),
                mock(PasswordEncoder.class),
                mock(JwtUtils.class),
                mock(SystemSettingRepository.class),
                mock(ActiveSessionRegistry.class));
        ReflectionTestUtils.setField(service, "adminEmails", adminEmails);
        ReflectionTestUtils.setField(service, "adminDomains", adminDomains);
        ReflectionTestUtils.setField(service, "adminDomainAutoPromotion", domainPromotion);
        return service;
    }

    @Test
    void aDomainAloneNeverGrantsAdminByDefault() {
        AuthService service = service("", "@bitsathy.ac.in", false);

        assertFalse(service.isAdminEmail("student@bitsathy.ac.in"),
                "the student cohort shares the staff domain; self-registration must not hand out ADMIN");
        assertFalse(service.isAdminEmail("anyone@bitsathy.ac.in"));
    }

    @Test
    void explicitAdminEmailsStillGrantAdminWhenDomainPromotionIsOff() {
        AuthService service = service("admin@example.com, ops@example.com", "@bitsathy.ac.in", false);

        assertTrue(service.isAdminEmail("admin@example.com"));
        assertTrue(service.isAdminEmail("ops@example.com"),
                "entries are trimmed and lower-cased");
        assertFalse(service.isAdminEmail("someone-else@example.com"),
                "an individual address must not widen to its whole domain");
    }

    @Test
    void domainPromotionWorksOnlyWhenExplicitlyEnabled() {
        AuthService service = service("", "bitsathy.ac.in", true);

        assertTrue(service.isAdminEmail("staff@bitsathy.ac.in"),
                "the previous behaviour is still available, but only as an explicit opt-in");
        assertFalse(service.isAdminEmail("staff@other.example.com"));
    }

    @Test
    void anEmptyConfigurationGrantsNothing() {
        AuthService service = service("", "", false);

        assertFalse(service.isAdminEmail("admin@example.com"));
        assertFalse(service.isAdminEmail(""));
    }

    @Test
    void theStartupWarningDoesNotThrowForEitherConfiguration() {
        service("", "@bitsathy.ac.in", false).warnAboutInertAdminDomains();
        service("", "@bitsathy.ac.in", true).warnAboutInertAdminDomains();
        service("", "", false).warnAboutInertAdminDomains();
    }
}
