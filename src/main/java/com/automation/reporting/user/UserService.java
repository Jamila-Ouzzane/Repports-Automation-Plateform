package com.automation.reporting.user;

import com.automation.reporting.report.ReportType;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {

    public static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<AppUser> findAll() {
        return repository.findAll(Sort.by("username"));
    }

    @Transactional(readOnly = true)
    public AppUser get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new UserManagementException(null, "Utilisateur introuvable"));
    }

    @Transactional(readOnly = true)
    public AppUser getByUsername(String username) {
        return repository.findByUsername(normalize(username))
                .orElseThrow(() -> new UserManagementException(null, "Utilisateur introuvable"));
    }

    public AppUser create(String username, String fullName, String email, Role role,
                          Set<ReportType> allowedReports, String rawPassword) {
        String name = normalize(username);
        if (repository.existsByUsername(name)) {
            throw new UserManagementException("username", "Cet identifiant est déjà utilisé");
        }
        AppUser user = new AppUser(name, fullName.trim(), blankToNull(email), passwordEncoder.encode(rawPassword), role);
        user.setAllowedReports(allowedReports);
        return repository.save(user);
    }

    /**
     * Updates a user. The username cannot change. {@code newPassword} is optional.
     * {@code actingUsername} is the administrator doing the change: they cannot remove their own admin role.
     */
    public AppUser update(long id, String fullName, String email, Role role,
                          Set<ReportType> allowedReports, String newPassword, String actingUsername) {
        AppUser user = get(id);
        if (isSelf(user, actingUsername) && role != Role.ADMIN) {
            throw new UserManagementException("role", "Vous ne pouvez pas retirer votre propre rôle administrateur");
        }
        if (user.getRole() == Role.ADMIN && role != Role.ADMIN && user.isEnabled()) {
            requireAnotherActiveAdmin();
        }
        user.setFullName(fullName.trim());
        user.setEmail(blankToNull(email));
        user.setRole(role);
        user.setAllowedReports(allowedReports);
        if (newPassword != null && !newPassword.isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(newPassword));
        }
        return user;
    }

    public void setEnabled(long id, boolean enabled, String actingUsername) {
        AppUser user = get(id);
        if (!enabled && isSelf(user, actingUsername)) {
            throw new UserManagementException(null, "Vous ne pouvez pas désactiver votre propre compte");
        }
        if (!enabled && user.getRole() == Role.ADMIN && user.isEnabled()) {
            requireAnotherActiveAdmin();
        }
        user.setEnabled(enabled);
    }

    public void changeOwnPassword(String username, String currentPassword, String newPassword) {
        AppUser user = getByUsername(username);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new UserManagementException("currentPassword", "Mot de passe actuel incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
    }

    @Transactional(readOnly = true)
    public boolean hasUsers() {
        return repository.count() > 0;
    }

    private void requireAnotherActiveAdmin() {
        if (repository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1) {
            throw new UserManagementException(null, "Il doit rester au moins un administrateur actif");
        }
    }

    private static boolean isSelf(AppUser user, String actingUsername) {
        return actingUsername != null && user.getUsername().equals(normalize(actingUsername));
    }

    private static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
