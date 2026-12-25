package com.skillquest.gamification.repository;

import java.util.UUID;

import com.skillquest.gamification.domain.Metier;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MetierRepository extends JpaRepository<Metier, UUID> {
}
