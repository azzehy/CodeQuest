package com.codequest.backend.player;

import java.util.List;

public record PlayerPage(List<PlayerAdminView> items, int page, int size, long totalItems) {
}
