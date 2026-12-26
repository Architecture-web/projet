package com.skillquest.auth.config;

import com.skillquest.auth.model.Role;
import com.skillquest.auth.model.RoleCode;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.RoleRepository;
import com.skillquest.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;


@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    public CommandLineRunner initRoles(RoleRepository roleRepository, UserRepository userRepository,
                                       PasswordEncoder passwordEncoder,
                                       @Value("${app.admin.email:}") String adminEmail,
                                       @Value("${app.admin.password:}") String adminPassword) {
        return args -> {
            for (RoleCode code : RoleCode.values()) {
                if (roleRepository.findByCode(code).isEmpty()) {
                    log.info("Initialisation du rôle : {}", code);
                    roleRepository.save(new Role(code, "Rôle système standard : " + code.name()));
                }
            }
            // Seul moyen de créer un administrateur : ADMIN_EMAIL et ADMIN_PASSWORD au démarrage
            String email = adminEmail.toLowerCase().trim();
            if (!email.isEmpty() && !adminPassword.isBlank() && !userRepository.existsByEmail(email)) {
                User admin = new User(email, passwordEncoder.encode(adminPassword), "Admin", "SkillQuest");
                admin.addRole(roleRepository.findByCode(RoleCode.ROLE_ADMIN).orElseThrow());
                userRepository.save(admin);
                log.info("Compte administrateur initial créé");
            }
        };
    }
}
