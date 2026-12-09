package com.kovan.shop.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The account as its owner sees it (spec §6 "Profil yanıtı"). No hash, token or lockout data. */
public record ProfileView(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        boolean emailVerified,
        boolean commercialMessageConsent,
        List<String> roles,
        List<String> permissions,
        Instant createdAt) {}
