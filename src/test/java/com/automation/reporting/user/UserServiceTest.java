package com.automation.reporting.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.automation.reporting.report.ReportType;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/** Each test runs in a transaction that is rolled back. The database starts with admin, manager and employe. */
@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    UserService service;

    @Autowired
    PasswordEncoder encoder;

    @Test
    void initialUsersAreCreated() {
        assertThat(service.findAll()).extracting(AppUser::getUsername).contains("admin", "manager", "employe");
        assertThat(service.getByUsername("admin").getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void createStoresHashedPasswordAndLowerCaseUsername() {
        AppUser user = service.create("  K.Alami ", "Karim Alami", "k.alami@example.com",
                Role.MANAGER, Set.of(ReportType.PRODUCTION), "motdepasse");

        assertThat(user.getUsername()).isEqualTo("k.alami");
        assertThat(user.getPasswordHash()).isNotEqualTo("motdepasse").startsWith("{bcrypt}");
        assertThat(encoder.matches("motdepasse", user.getPasswordHash())).isTrue();
    }

    @Test
    void usernamesAreUnique() {
        assertThatThrownBy(() -> service.create("ADMIN", "Autre", null, Role.EMPLOYE, Set.of(), "motdepasse"))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("déjà utilisé");
    }

    @Test
    void reportAccessDependsOnRoleAndAllowedTypes() {
        AppUser employee = service.create("op1", "Opérateur", null, Role.EMPLOYE,
                Set.of(ReportType.PRODUCTION), "motdepasse");

        assertThat(employee.canView(ReportType.PRODUCTION)).isTrue();
        assertThat(employee.canView(ReportType.QUALITE)).isFalse();
        assertThat(service.getByUsername("admin").canView(ReportType.QUALITE)).isTrue();
    }

    @Test
    void updateKeepsPasswordWhenBlank() {
        AppUser user = service.create("op2", "Opérateur", null, Role.EMPLOYE, Set.of(), "motdepasse");
        String hash = user.getPasswordHash();

        service.update(user.getId(), "Nouveau nom", "op2@example.com", Role.MANAGER,
                Set.of(ReportType.QUALITE), "", "admin");

        assertThat(user.getFullName()).isEqualTo("Nouveau nom");
        assertThat(user.getRole()).isEqualTo(Role.MANAGER);
        assertThat(user.getAllowedReports()).containsExactly(ReportType.QUALITE);
        assertThat(user.getPasswordHash()).isEqualTo(hash);
    }

    @Test
    void adminCannotDisableThemselves() {
        long adminId = service.getByUsername("admin").getId();

        assertThatThrownBy(() -> service.setEnabled(adminId, false, "admin"))
                .isInstanceOf(UserManagementException.class);
    }

    @Test
    void adminCannotRemoveTheirOwnAdminRole() {
        AppUser admin = service.getByUsername("admin");

        assertThatThrownBy(() -> service.update(admin.getId(), "Admin", null, Role.MANAGER, Set.of(), null, "admin"))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("propre rôle");
    }

    @Test
    void lastActiveAdminCannotBeDisabledByAnotherAdmin() {
        service.create("admin2", "Admin 2", null, Role.ADMIN, Set.of(), "motdepasse");
        long adminId = service.getByUsername("admin").getId();
        long admin2Id = service.getByUsername("admin2").getId();

        service.setEnabled(adminId, false, "admin2");

        assertThatThrownBy(() -> service.update(admin2Id, "Admin 2", null, Role.EMPLOYE, Set.of(), null, "someone"))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("au moins un administrateur");
    }

    @Test
    void changeOwnPasswordChecksCurrentPassword() {
        service.create("op3", "Opérateur", null, Role.EMPLOYE, Set.of(), "ancien-mdp");

        assertThatThrownBy(() -> service.changeOwnPassword("op3", "faux", "nouveau-mdp"))
                .isInstanceOf(UserManagementException.class);

        service.changeOwnPassword("op3", "ancien-mdp", "nouveau-mdp");
        assertThat(encoder.matches("nouveau-mdp", service.getByUsername("op3").getPasswordHash())).isTrue();
    }
}
