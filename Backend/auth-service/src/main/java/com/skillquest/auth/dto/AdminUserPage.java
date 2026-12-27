package com.skillquest.auth.dto;

import com.skillquest.auth.model.AccountStatus;
import com.skillquest.auth.model.AuthProvider;

import java.util.List;
import java.util.Map;

/** Une page de comptes, et les totaux de toute la plateforme (sans tenir compte des filtres). */
public record AdminUserPage(List<AdminUserResponse> users, int page, int totalPages, long totalFound,
                            Map<AccountStatus, Long> byStatus, Map<AuthProvider, Long> byProvider) {
}
