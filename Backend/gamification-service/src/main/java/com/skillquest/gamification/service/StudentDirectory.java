package com.skillquest.gamification.service;

import java.util.List;
import java.util.Optional;

import com.skillquest.gamification.client.AuthClient;
import com.skillquest.gamification.client.AuthClient.UserContact;
import com.skillquest.gamification.domain.UserProfileGamification;
import com.skillquest.gamification.repository.UserProfileRepository;

import org.springframework.stereotype.Service;

/** Étudiants joignables : profil gamification, rôle ROLE_STUDENT et adresse e-mail connue. */
@Service
public class StudentDirectory {

    private final UserProfileRepository profileRepository;
    private final AuthClient authClient;

    public StudentDirectory(UserProfileRepository profileRepository, AuthClient authClient) {
        this.profileRepository = profileRepository;
        this.authClient = authClient;
    }

    public List<UserContact> students() {
        return profileRepository.findAll().stream()
                .map(UserProfileGamification::getUserId)
                .map(authClient::fetchUser)
                .flatMap(Optional::stream)
                .filter(u -> u.roles() != null && u.roles().contains("ROLE_STUDENT") && u.email() != null)
                .toList();
    }
}
