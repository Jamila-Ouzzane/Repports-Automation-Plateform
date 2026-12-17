package com.automation.reporting.user;

import com.automation.reporting.report.ReportType;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator when the database has no users, so that
 * someone can log in and create the other accounts.
 *
 * <p>If {@code app.security.initial-admin.password} is empty, a random password
 * is generated and written once in the logs.
 */
@Component
public class InitialUsersLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialUsersLoader.class);

    @ConfigurationProperties(prefix = "app.security")
    public record Properties(@DefaultValue InitialAdmin initialAdmin, @DefaultValue("false") boolean demoUsers) {

        public record InitialAdmin(@DefaultValue("admin") String username, @DefaultValue("") String password) {
        }
    }

    private final UserService userService;
    private final Properties properties;

    public InitialUsersLoader(UserService userService, Properties properties) {
        this.userService = userService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userService.hasUsers()) {
            return;
        }
        String username = properties.initialAdmin().username();
        String password = properties.initialAdmin().password();
        boolean generated = password.isBlank();
        if (generated) {
            password = randomPassword();
        }
        userService.create(username, "Administrateur", null, Role.ADMIN, Set.of(), password);
        if (generated) {
            log.warn("Compte administrateur initial créé : identifiant '{}', mot de passe '{}'. "
                    + "Changez ce mot de passe après la première connexion.", username, password);
        } else {
            log.info("Compte administrateur initial créé : identifiant '{}'", username);
        }

        if (properties.demoUsers()) {
            userService.create("manager", "Responsable démo", null, Role.MANAGER,
                    Set.of(ReportType.PRODUCTION, ReportType.QUALITE), "manager");
            userService.create("employe", "Employé démo", null, Role.EMPLOYE,
                    Set.of(ReportType.PRODUCTION), "employe");
            log.info("Utilisateurs de démonstration créés : manager / manager, employe / employe");
        }
    }

    private static String randomPassword() {
        byte[] bytes = new byte[12];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
